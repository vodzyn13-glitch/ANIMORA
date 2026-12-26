package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AspectRatioOption
import com.example.data.model.CostEstimator
import com.example.data.model.ImageAsset
import com.example.data.model.ProjectStatus
import com.example.data.model.StoryProject
import com.example.data.model.UiState
import com.example.data.model.VideoAsset
import com.example.data.model.VideoJobStatus
import com.example.ui.components.EmptyStudioState
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.AnimoraBorder
import com.example.ui.theme.AnimoraBorderBright
import com.example.ui.theme.AnimoraCyan
import com.example.ui.theme.AnimoraCyanContainer
import com.example.ui.theme.AnimoraGold
import com.example.ui.theme.AnimoraGoldContainer
import com.example.ui.theme.AnimoraLavender
import com.example.ui.theme.AnimoraOrchid
import com.example.ui.theme.AnimoraPrimaryDeep
import com.example.ui.theme.AnimoraSuccess
import com.example.ui.theme.AnimoraSuccessContainer
import com.example.ui.theme.AnimoraSurface
import com.example.ui.theme.AnimoraSurfaceHigh
import com.example.ui.theme.AnimoraSurfaceHighest
import com.example.ui.theme.AnimoraTextMuted
import com.example.ui.theme.AnimoraViolet
import java.io.File

@Composable
fun HomeScreen(
    userName: String,
    projectsState: UiState<List<StoryProject>>,
    imagesState: UiState<List<ImageAsset>>,
    videosState: UiState<List<VideoAsset>>,
    veoConnected: Boolean,
    paidIntegrationsEnabled: Boolean,
    onCreateNewProject: () -> Unit,
    onOpenImages: () -> Unit,
    onOpenVideos: () -> Unit,
    onOpenProject: (StoryProject) -> Unit,
    onUseInspiration: (String) -> Unit
) {
    val projects = (projectsState as? UiState.Success)?.data.orEmpty()
    val images = (imagesState as? UiState.Success)?.data.orEmpty()
    val videos = (videosState as? UiState.Success)?.data.orEmpty()
    val firstName = remember(userName) {
        userName.trim().substringBefore(" ").ifBlank { "Kreator" }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Greeting Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Halo, $firstName",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = stringResource(R.string.tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AnimoraTextMuted
                    )
                }
                StatusPill(
                    label = when {
                        !paidIntegrationsEnabled -> "FREE ENGINE ACTIVE (Rp 0)"
                        veoConnected -> "PRO + VEO LIVE"
                        else -> "PRO MODE AKTIF"
                    },
                    color = if (!paidIntegrationsEnabled || veoConnected) AnimoraSuccess else AnimoraGold,
                    containerColor = if (!paidIntegrationsEnabled || veoConnected) AnimoraSuccessContainer else AnimoraGoldContainer
                )
            }
        }

        // Hero Studio Banner with Create New Project CTA
        item {
            val heroPreview = if (LocalInspectionMode.current) {
                painterResource(R.drawable.img_hero_studio_1798298992052)
            } else null

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.dp, AnimoraBorderBright.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
            ) {
                AsyncImage(
                    model = R.drawable.img_hero_studio_1798298992052,
                    contentDescription = "Banner studio produksi animasi AI",
                    placeholder = heroPreview,
                    error = heroPreview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f),
                    contentScale = ContentScale.Crop
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0x330A0514),
                                    Color(0xB80A0514),
                                    Color(0xEE0D061B)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = AnimoraGold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (paidIntegrationsEnabled) {
                                "FREE + PRO ENGINE TERSEDIA"
                            } else {
                                "100% GRATIS • RP 0 • TANPA KARTU KREDIT"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (paidIntegrationsEnabled) AnimoraGold else AnimoraSuccess
                        )
                    }
                    Text(
                        text = if (paidIntegrationsEnabled) {
                            "Studio Produksi Kartun Hybrid"
                        } else {
                            "Produksi Kartun AI Otomatis"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = if (paidIntegrationsEnabled) {
                            "Gunakan engine gratis secara default atau buka Imagen 3 / Nano Banana / Veo dengan konfirmasi biaya."
                        } else {
                            "Gemini menulis cerita & 1–10 adegan, Free Image Engine membuat visual, dan Local Renderer merangkai video MP4 bersuara langsung di HP."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = AnimoraLavender
                    )
                    Spacer(Modifier.height(2.dp))
                    GradientPrimaryButton(
                        text = stringResource(R.string.home_create_project),
                        icon = Icons.Rounded.Add,
                        onClick = onCreateNewProject,
                        testTag = "home_create_project_button"
                    )
                }
            }
        }

        // Quick Studio Metrics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricTile(
                    icon = Icons.Rounded.FolderOpen,
                    value = projects.size.toString(),
                    label = "Proyek",
                    accent = AnimoraLavender,
                    onClick = onCreateNewProject,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    icon = Icons.Rounded.Palette,
                    value = images.size.toString(),
                    label = "Gambar",
                    accent = AnimoraOrchid,
                    onClick = onOpenImages,
                    modifier = Modifier.weight(1f)
                )
                MetricTile(
                    icon = Icons.Rounded.MovieCreation,
                    value = videos.size.toString(),
                    label = "Video Job",
                    accent = AnimoraCyan,
                    onClick = onOpenVideos,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Curated Inspiration Story Templates
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                StudioSectionHeader(
                    title = stringResource(R.string.home_inspiration_title),
                    subtitle = "Ketuk ide untuk langsung mengisi Story Engine"
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        InspirationCard(
                            imageRes = R.drawable.img_story_forest_1798298992174,
                            badge = "DONGENG NUSANTARA",
                            title = "Lentera Hutan Bambu",
                            prompt = "Petualangan anak penjelajah Indonesia yang menemukan lentera ajaib di hutan bambu berkabut ungu bersama kunang-kunang.",
                            onClick = { onUseInspiration(it) }
                        )
                    }
                    item {
                        InspirationCard(
                            imageRes = R.drawable.img_story_ocean_1798298992280,
                            badge = "FANTASI BAWAH LAUT",
                            title = "Penyu & Kerajaan Ubur-Ubur",
                            prompt = "Seekor penyu kecil berkacamata petualang menjelajahi kerajaan karang malam yang diterangi ubur-ubur ungu bioluminesen.",
                            onClick = { onUseInspiration(it) }
                        )
                    }
                }
            }
        }

        // Recent Projects List
        item {
            StudioSectionHeader(
                title = stringResource(R.string.home_recent_projects),
                subtitle = "${projects.size} proyek tersimpan di akun Google Anda",
                actionLabel = if (projects.isNotEmpty()) "Buat Baru" else null,
                onActionClick = onCreateNewProject
            )
        }

        when (projectsState) {
            is UiState.Loading -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = AnimoraViolet)
                    }
                }
            }
            is UiState.Error -> {
                item {
                    StudioCard {
                        Text(
                            text = projectsState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            is UiState.Success -> {
                if (projects.isEmpty()) {
                    item {
                        EmptyStudioState(
                            icon = Icons.Rounded.AutoAwesome,
                            title = "Studio Masih Kosong",
                            description = stringResource(R.string.home_empty_projects)
                        )
                    }
                } else {
                    items(projects.take(6), key = { it.id }) { project ->
                        ProjectRowCard(
                            project = project,
                            onClick = { onOpenProject(project) }
                        )
                    }
                }
            }
        }

        // Recent Images Strip
        if (images.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioSectionHeader(
                        title = stringResource(R.string.home_recent_images),
                        subtitle = "Hasil terbaru Gemini Free & Pollinations",
                        actionLabel = "Lihat Semua",
                        onActionClick = onOpenImages
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(images.take(8), key = { it.id }) { img ->
                            RecentImageTile(image = img, onClick = onOpenImages)
                        }
                    }
                }
            }
        }

        // Recent Video Jobs Strip
        if (videos.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StudioSectionHeader(
                        title = stringResource(R.string.home_recent_videos),
                        subtitle = "Video MP4 lokal & job Veo terbaru",
                        actionLabel = "Lihat Semua",
                        onActionClick = onOpenVideos
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(videos.take(8), key = { it.id }) { vid ->
                            RecentVideoTile(video = vid, onClick = onOpenVideos)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .border(1.dp, AnimoraBorder, RoundedCornerShape(18.dp)),
        color = AnimoraSurfaceHigh,
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = AnimoraTextMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InspirationCard(
    imageRes: Int,
    badge: String,
    title: String,
    prompt: String,
    onClick: (String) -> Unit
) {
    val previewPainter = if (LocalInspectionMode.current) painterResource(imageRes) else null
    Box(
        modifier = Modifier
            .width(250.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, AnimoraBorder, RoundedCornerShape(20.dp))
            .clickable { onClick(prompt) }
    ) {
        AsyncImage(
            model = imageRes,
            contentDescription = title,
            placeholder = previewPainter,
            error = previewPainter,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xCC0B0617), Color(0xF00B0617))
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = AnimoraGold
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ProjectRowCard(
    project: StoryProject,
    onClick: () -> Unit
) {
    val status = ProjectStatus.fromRaw(project.status)
    val ratio = AspectRatioOption.fromRaw(project.aspectRatio)
    val hasCoverFile = remember(project.coverImagePath) {
        project.coverImagePath.isNotBlank() && File(project.coverImagePath).exists()
    }

    StudioCard(
        onClick = onClick,
        modifier = Modifier.testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AnimoraSurfaceHighest)
                    .border(1.dp, AnimoraBorder, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (hasCoverFile) {
                    AsyncImage(
                        model = File(project.coverImagePath),
                        contentDescription = project.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AnimoraLavender,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusPill(
                        label = status.label.uppercase(),
                        color = if (status == ProjectStatus.ASSETS_READY || status == ProjectStatus.COMPLETED) AnimoraSuccess else AnimoraLavender,
                        containerColor = if (status == ProjectStatus.ASSETS_READY || status == ProjectStatus.COMPLETED) AnimoraSuccessContainer else AnimoraPrimaryDeep.copy(alpha = 0.7f)
                    )
                    Text(
                        text = ratio.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = AnimoraTextMuted
                    )
                }
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${project.scenes.size} adegan • ${project.imageCount} gambar • ${project.videoCount} klip • ${CostEstimator.formatUsd(project.estimatedCostUsd)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = AnimoraTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = "Buka proyek",
                tint = AnimoraLavender,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun RecentImageTile(
    image: ImageAsset,
    onClick: () -> Unit
) {
    val fileExists = remember(image.localFilePath) {
        image.localFilePath.isNotBlank() && File(image.localFilePath).exists()
    }
    Column(
        modifier = Modifier
            .width(142.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AnimoraSurfaceHigh)
            .border(1.dp, AnimoraBorder, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(AnimoraSurfaceHighest),
            contentAlignment = Alignment.Center
        ) {
            if (fileExists) {
                AsyncImage(
                    model = File(image.localFilePath),
                    contentDescription = image.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Image,
                    contentDescription = null,
                    tint = AnimoraTextMuted
                )
            }
        }
        Text(
            text = image.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun RecentVideoTile(
    video: VideoAsset,
    onClick: () -> Unit
) {
    val status = VideoJobStatus.fromRaw(video.status)
    Surface(
        modifier = Modifier
            .width(196.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = AnimoraSurfaceHigh,
        border = BorderStroke(1.dp, AnimoraBorder)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (status == VideoJobStatus.SUCCEEDED) Icons.Rounded.PlayArrow else Icons.Rounded.VideoLibrary,
                    contentDescription = null,
                    tint = AnimoraCyan,
                    modifier = Modifier.size(20.dp)
                )
                StatusPill(
                    label = status.label,
                    color = if (status == VideoJobStatus.SUCCEEDED) AnimoraSuccess else AnimoraCyan,
                    containerColor = if (status == VideoJobStatus.SUCCEEDED) AnimoraSuccessContainer else AnimoraCyanContainer
                )
            }
            Text(
                text = video.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${video.durationSeconds} dtk • ${AspectRatioOption.fromRaw(video.aspectRatio).label}",
                style = MaterialTheme.typography.labelSmall,
                color = AnimoraTextMuted
            )
        }
    }
}
