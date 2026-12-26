package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AspectRatioOption
import com.example.data.model.CostEstimator
import com.example.data.model.FreeModelRegistry
import com.example.data.model.ImageAsset
import com.example.data.model.ImageEngineMode
import com.example.data.model.ImageModelOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.ImageStudioMode
import com.example.data.model.StoryProject
import com.example.data.model.UiState
import com.example.ui.components.AspectRatioSelector
import com.example.ui.components.EmptyStudioState
import com.example.ui.components.GradientPrimaryButton
import com.example.ui.components.ShimmerGenerationBox
import com.example.ui.components.StatusPill
import com.example.ui.components.StudioCard
import com.example.ui.components.StudioSectionHeader
import com.example.ui.theme.AnimoraBorder
import com.example.ui.theme.AnimoraCyan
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
import com.example.ui.theme.AnimoraViolet
import com.example.ui.viewmodel.ImageGenState
import com.example.ui.viewmodel.ImageStudioDraft
import java.io.File

@Composable
fun ImageStudioScreen(
    draft: ImageStudioDraft,
    genState: ImageGenState,
    projects: List<StoryProject>,
    imagesState: UiState<List<ImageAsset>>,
    paidIntegrationsEnabled: Boolean,
    hasByoGeminiKey: Boolean = false,
    onUpdateDraft: ((ImageStudioDraft) -> ImageStudioDraft) -> Unit,
    onAttachReferenceUri: (Uri) -> Unit,
    onImportFreeImageUri: (Uri) -> Unit,
    onClearImportedImage: () -> Unit,
    onGenerateClick: () -> Unit,
    onRegenerateImage: (ImageAsset) -> Unit = {},
    onUseAsReference: (ImageAsset) -> Unit,
    onSendToVideo: (ImageAsset) -> Unit,
    onExportImage: (ImageAsset) -> Unit,
    onDeleteImage: (ImageAsset) -> Unit,
    onPromptCopied: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val clipboard = LocalClipboardManager.current

    val referencePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onAttachReferenceUri(uri)
    }

    val freeImportPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onImportFreeImageUri(uri)
    }

    var projectDropdownExpanded by remember { mutableStateOf(false) }
    var filterProjectId by remember { mutableStateOf("") }
    var showModelMatrix by remember { mutableStateOf(false) }
    val allImages = (imagesState as? UiState.Success)?.data.orEmpty()
    val filteredImages = remember(allImages, filterProjectId) {
        if (filterProjectId.isBlank()) allImages else allImages.filter { it.projectId == filterProjectId }
    }
    val estCost = CostEstimator.estimateImageUsd(draft.model, draft.resolution)
    val isImportMode = draft.engineMode == ImageEngineMode.FREE_IMPORT
    val isPaidMode = draft.engineMode == ImageEngineMode.PREMIUM_NANO_BANANA
    val isFreeAiMode = draft.engineMode == ImageEngineMode.GEMINI_FREE || draft.engineMode == ImageEngineMode.POLLINATIONS_FREE
    val isFreeEngine = draft.engineMode.isFree

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(
                    label = when (draft.engineMode) {
                        ImageEngineMode.GEMINI_FREE -> if (hasByoGeminiKey) "GEMINI FREE IMAGE • Rp 0" else "GEMINI FREE (AUTO-FALLBACK POLLINATIONS)"
                        ImageEngineMode.POLLINATIONS_FREE -> "POLLINATIONS FREE • TANPA KEY (Rp 0)"
                        ImageEngineMode.FREE_IMPORT -> "MANUAL IMPORT • GRATIS (Rp 0)"
                        ImageEngineMode.PREMIUM_NANO_BANANA -> if (paidIntegrationsEnabled) "PRO / PAID • KONFIRMASI BIAYA" else "PRO / PAID • TERKUNCI"
                    },
                    color = if (isFreeEngine) AnimoraSuccess else AnimoraGold,
                    containerColor = if (isFreeEngine) AnimoraSuccessContainer else AnimoraGoldContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.image_studio_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = draft.engineMode.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AnimoraTextMuted
                )
            }
        }

        // 4-Engine Mode Switcher (Gemini Free, Pollinations Free, Import, Pro/Paid)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ImageEngineMode.entries.forEach { engine ->
                    val selected = draft.engineMode == engine
                    FilterChip(
                        selected = selected,
                        onClick = {
                            onUpdateDraft {
                                it.copy(
                                    engineMode = engine,
                                    mode = when (engine) {
                                        ImageEngineMode.FREE_IMPORT -> ImageStudioMode.FREE_IMPORT
                                        else -> if (it.mode == ImageStudioMode.FREE_IMPORT) ImageStudioMode.TEXT_TO_IMAGE else it.mode
                                    }
                                )
                            }
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = when (engine) {
                                    ImageEngineMode.GEMINI_FREE -> Icons.Rounded.AutoAwesome
                                    ImageEngineMode.POLLINATIONS_FREE -> Icons.Rounded.Palette
                                    ImageEngineMode.FREE_IMPORT -> Icons.Rounded.Upload
                                    ImageEngineMode.PREMIUM_NANO_BANANA -> Icons.Rounded.WarningAmber
                                },
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(engine.shortLabel) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("img_engine_${engine.name.lowercase()}"),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = if (engine.isFree) AnimoraSuccessContainer else AnimoraGoldContainer,
                            selectedLabelColor = if (engine.isFree) AnimoraSuccess else AnimoraGold,
                            selectedLeadingIconColor = if (engine.isFree) AnimoraSuccess else AnimoraGold
                        )
                    )
                }
            }
        }

        // Honest Model Availability & Fallback Info Card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                color = if (isFreeEngine) AnimoraSuccessContainer.copy(alpha = 0.42f) else AnimoraGoldContainer.copy(alpha = 0.65f),
                border = BorderStroke(
                    1.dp,
                    if (isFreeEngine) AnimoraSuccess.copy(alpha = 0.4f) else AnimoraGold.copy(alpha = 0.45f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (isFreeEngine) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = if (isFreeEngine) AnimoraSuccess else AnimoraGold,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = when (draft.engineMode) {
                                    ImageEngineMode.GEMINI_FREE -> if (hasByoGeminiKey) "Gemini Free Tier Siap" else "Auto-Fallback Pollinations Siap"
                                    ImageEngineMode.POLLINATIONS_FREE -> "Pollinations Free Aktif (Rp 0)"
                                    ImageEngineMode.FREE_IMPORT -> "Manual Import Gratis (Rp 0)"
                                    ImageEngineMode.PREMIUM_NANO_BANANA -> if (paidIntegrationsEnabled) "Pro/Paid Aktif (Konfirmasi)" else "Pro/Paid Terkunci"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isFreeEngine) AnimoraSuccess else AnimoraGold
                            )
                        }
                        OutlinedButton(
                            onClick = { showModelMatrix = !showModelMatrix },
                            modifier = Modifier.heightIn(min = 48.dp),
                            border = BorderStroke(
                                1.dp,
                                if (isFreeEngine) AnimoraSuccess.copy(alpha = 0.5f) else AnimoraGold.copy(alpha = 0.5f)
                            )
                        ) {
                            Icon(Icons.Rounded.Info, null, Modifier.size(16.dp), tint = AnimoraLavender)
                            Spacer(Modifier.width(4.dp))
                            Text(if (showModelMatrix) "Tutup" else "Info", color = AnimoraLavender)
                        }
                    }

                    Text(
                        text = when (draft.engineMode) {
                            ImageEngineMode.GEMINI_FREE -> if (hasByoGeminiKey) {
                                "Menggunakan endpoint resmi gemini-2.5-flash-image dengan API Key gratis Anda. Jika kuota harian habis, otomatis beralih ke Pollinations Free."
                            } else {
                                "API Key Google AI Studio belum diisi — otomatis memakai Pollinations Free (tanpa key, Rp 0). Anda dapat mengisi key gratis kapan saja di Settings."
                            }
                            ImageEngineMode.POLLINATIONS_FREE -> "Generator gambar gratis image.pollinations.ai mendukung rasio 9:16, 16:9 & 1:1 tanpa API key dan tanpa biaya."
                            ImageEngineMode.FREE_IMPORT -> "Pilih gambar dari galeri HP dengan Android Photo Picker + auto-crop sesuai rasio (9:16, 16:9, 1:1)."
                            ImageEngineMode.PREMIUM_NANO_BANANA -> "Model Imagen 3 Ultra & Nano Banana dikunci di balik sakelar mode berbayar di Settings."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )

                    if (showModelMatrix) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(AnimoraSurface.copy(alpha = 0.85f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ModelStatusRow(FreeModelRegistry.GEMINI_FREE_IMAGE, "Gemini Free Image", "GRATIS • BYO Key", AnimoraSuccess)
                            ModelStatusRow(FreeModelRegistry.POLLINATIONS_FREE, "Pollinations AI", "GRATIS • Tanpa Key", AnimoraSuccess)
                            ModelStatusRow(FreeModelRegistry.LOCAL_IMPORT_FREE, "Upload / Impor", "GRATIS • Lokal", AnimoraSuccess)
                            ImageModelOption.entries.forEach { m ->
                                ModelStatusRow(
                                    modelId = m.modelId,
                                    label = m.displayName,
                                    costLabel = "PAID • ${CostEstimator.formatUsd(m.baseCostUsd)}+",
                                    color = AnimoraGold
                                )
                            }
                        }
                    }

                    if ((draft.engineMode == ImageEngineMode.GEMINI_FREE && !hasByoGeminiKey) || (isPaidMode && !paidIntegrationsEnabled)) {
                        OutlinedButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("image_open_settings_mode_button"),
                            border = BorderStroke(1.dp, if (isPaidMode) AnimoraGold else AnimoraSuccess)
                        ) {
                            Icon(Icons.Rounded.Settings, null, Modifier.size(16.dp), tint = if (isPaidMode) AnimoraGold else AnimoraSuccess)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isPaidMode) "Aktifkan Mode Pro di Settings" else "Isi API Key Gratis di Settings",
                                color = if (isPaidMode) AnimoraGold else AnimoraSuccess
                            )
                        }
                    }
                }
            }
        }

        // Mode Chips (for Free AI & Premium)
        if (!isImportMode) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ImageStudioMode.entries
                        .filter {
                            if (isFreeAiMode) {
                                it == ImageStudioMode.TEXT_TO_IMAGE || it == ImageStudioMode.CHARACTER_REF
                            } else {
                                it != ImageStudioMode.FREE_IMPORT
                            }
                        }
                        .forEach { mode ->
                            FilterChip(
                                selected = draft.mode == mode,
                                onClick = { onUpdateDraft { it.copy(mode = mode) } },
                                label = { Text(mode.label) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("img_mode_${mode.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AnimoraPrimaryDeep,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                }
            }
        }

        // Free Mode Upload & Import Card
        if (isImportMode) {
            item {
                StudioCard(highlighted = true) {
                    Text(
                        text = "Upload Gambar Sendiri / Impor Eksternal",
                        style = MaterialTheme.typography.titleMedium,
                        color = AnimoraSuccess
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Buat gambar dengan generator eksternal gratis menggunakan prompt di bawah, lalu impor hasilnya ke proyek ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AnimoraTextMuted
                    )
                    Spacer(Modifier.height(12.dp))

                    if (draft.importedBitmap != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(draft.aspectRatio.floatRatio.coerceIn(0.56f, 1.9f))
                                .clip(RoundedCornerShape(16.dp))
                                .background(AnimoraSurfaceHighest)
                                .border(1.dp, AnimoraSuccess.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                        ) {
                            Image(
                                bitmap = draft.importedBitmap.asImageBitmap(),
                                contentDescription = "Preview gambar impor",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = if (draft.cropImportedToRatio) ContentScale.Crop else ContentScale.Fit
                            )
                            IconButton(
                                onClick = onClearImportedImage,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .background(Color(0xAA0B0617), RoundedCornerShape(12.dp))
                            ) {
                                Icon(Icons.Rounded.Close, "Batalkan gambar impor", tint = Color.White)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Crop otomatis ke rasio ${draft.aspectRatio.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = draft.importedLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AnimoraTextMuted
                                )
                            }
                            Switch(
                                checked = draft.cropImportedToRatio,
                                onCheckedChange = { checked ->
                                    onUpdateDraft { it.copy(cropImportedToRatio = checked) }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AnimoraSuccess
                                )
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                freeImportPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("upload_free_image_button"),
                            border = BorderStroke(1.dp, AnimoraSuccess)
                        ) {
                            Icon(Icons.Rounded.Upload, null, Modifier.size(18.dp), tint = AnimoraSuccess)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (draft.importedBitmap == null) "Pilih Gambar" else "Ganti",
                                color = AnimoraSuccess,
                                maxLines = 1
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                val fullPrompt = buildString {
                                    append(draft.prompt.ifBlank { "Cartoon storytelling illustration" })
                                    if (draft.characterName.isNotBlank()) append("\nCharacter: ${draft.characterName}")
                                    append("\nAspect ratio: ${draft.aspectRatio.label}, Target quality: ${draft.resolution.label}")
                                }
                                clipboard.setText(AnnotatedString(fullPrompt))
                                onPromptCopied("Prompt siap tempel ke generator eksternal disalin!")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("copy_image_prompt_button"),
                            border = BorderStroke(1.dp, AnimoraViolet)
                        ) {
                            Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp), tint = AnimoraLavender)
                            Spacer(Modifier.width(6.dp))
                            Text("Salin Prompt", color = AnimoraLavender, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Prompt, Metadata & Reference Card (shared across Free & Premium)
        item {
            StudioCard(highlighted = !isImportMode) {
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { v -> onUpdateDraft { it.copy(title = v) } },
                    label = { Text("Judul Gambar (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraViolet,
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
                    label = { Text(if (isImportMode) "Prompt Visual / Catatan Gambar" else "Prompt Visual (${draft.mode.label})") },
                    placeholder = { Text(draft.mode.hint) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("image_prompt_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraViolet,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )

                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft.characterName,
                    onValueChange = { v -> onUpdateDraft { it.copy(characterName = v) } },
                    label = { Text("Nama Karakter untuk Konsistensi (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraViolet,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )

                // Reference Picker when Edit / Character Ref / Image Ref
                if (!isImportMode && draft.mode != ImageStudioMode.TEXT_TO_IMAGE) {
                    Spacer(Modifier.height(12.dp))
                    if (draft.referenceBitmap != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AnimoraSurface)
                                .border(1.dp, AnimoraViolet.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                bitmap = draft.referenceBitmap.asImageBitmap(),
                                contentDescription = "Gambar referensi terpilih",
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                                contentScale = ContentScale.Crop
                            )
                            Text(
                                text = draft.referenceLabel.ifBlank { "Referensi terpasang" },
                                style = MaterialTheme.typography.bodySmall,
                                color = AnimoraLavender,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = {
                                    onUpdateDraft { it.copy(referenceBitmap = null, referenceLabel = "") }
                                }
                            ) {
                                Icon(Icons.Rounded.Close, "Hapus referensi", tint = AnimoraError)
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                referencePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("pick_reference_image_button"),
                            border = BorderStroke(1.dp, AnimoraViolet)
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp), tint = AnimoraLavender)
                            Spacer(Modifier.width(8.dp))
                            Text("Pilih Gambar Referensi / Edit", color = AnimoraLavender)
                        }
                    }
                }
            }
        }

        // Aspect Ratio, Resolution, Premium Model, Project Link
        item {
            StudioCard {
                if (isPaidMode) {
                    Text(
                        text = "Model Pro/Paid (Nano Banana / Imagen 3)",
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
                        ImageModelOption.entries.forEach { model ->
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
                    Spacer(Modifier.height(14.dp))
                }

                Text(
                    text = "Rasio Gambar",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(8.dp))
                AspectRatioSelector(
                    selected = draft.aspectRatio,
                    onSelect = { ratio -> onUpdateDraft { it.copy(aspectRatio = ratio) } }
                )

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Resolusi:",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    ImageResolutionOption.entries.forEach { res ->
                        FilterChip(
                            selected = draft.resolution == res,
                            onClick = { onUpdateDraft { it.copy(resolution = res) } },
                            label = { Text(res.label) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AnimoraPrimaryDeep,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                // Project Linker
                Spacer(Modifier.height(10.dp))
                Box {
                    val selectedProjTitle = projects.firstOrNull { it.id == draft.projectId }?.title
                        ?: "Simpan Standalone (Tanpa Proyek)"
                    OutlinedButton(
                        onClick = { projectDropdownExpanded = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, AnimoraBorder)
                    ) {
                        Text(
                            text = "Proyek: $selectedProjTitle",
                            color = AnimoraLavender,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    DropdownMenu(
                        expanded = projectDropdownExpanded,
                        onDismissRequest = { projectDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Standalone (Tanpa Proyek)") },
                            onClick = {
                                onUpdateDraft { it.copy(projectId = "") }
                                projectDropdownExpanded = false
                            }
                        )
                        projects.forEach { p ->
                            DropdownMenuItem(
                                text = { Text(p.title) },
                                onClick = {
                                    onUpdateDraft { it.copy(projectId = p.id) }
                                    projectDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        }

        // Primary CTA
        item {
            when {
                isImportMode -> {
                    GradientPrimaryButton(
                        text = if (draft.importedBitmap != null) {
                            "Simpan Gambar Gratis ke Galeri"
                        } else {
                            "Upload / Impor Gambar (GRATIS)"
                        },
                        icon = Icons.Rounded.Upload,
                        enabled = genState !is ImageGenState.Loading,
                        loading = genState is ImageGenState.Loading,
                        testTag = "generate_image_button",
                        onClick = {
                            if (draft.importedBitmap != null) {
                                onGenerateClick()
                            } else {
                                freeImportPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        }
                    )
                }
                isFreeAiMode -> {
                    GradientPrimaryButton(
                        text = if (draft.engineMode == ImageEngineMode.GEMINI_FREE) {
                            "Generate Gambar Gratis (Gemini / Fallback)"
                        } else {
                            "Generate Gambar Gratis (Pollinations)"
                        },
                        icon = Icons.Rounded.AutoAwesome,
                        enabled = genState !is ImageGenState.Loading,
                        loading = genState is ImageGenState.Loading,
                        testTag = "generate_image_button",
                        onClick = onGenerateClick
                    )
                }
                paidIntegrationsEnabled -> {
                    GradientPrimaryButton(
                        text = "Generate ${draft.model.displayName} (${CostEstimator.formatUsd(estCost)} • Paid)",
                        icon = Icons.Rounded.AutoAwesome,
                        enabled = genState !is ImageGenState.Loading,
                        loading = genState is ImageGenState.Loading,
                        testTag = "generate_image_button",
                        onClick = onGenerateClick
                    )
                }
                else -> {
                    OutlinedButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("generate_image_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, AnimoraGold.copy(alpha = 0.65f))
                    ) {
                        Icon(Icons.Rounded.WarningAmber, null, Modifier.size(18.dp), tint = AnimoraGold)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Mode Pro Terkunci (Buka di Settings)",
                            color = AnimoraGold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Live Generation / Save Preview
        item {
            when (genState) {
                is ImageGenState.Loading -> {
                    ShimmerGenerationBox(
                        label = genState.label,
                        aspectRatio = draft.aspectRatio.floatRatio
                    )
                }
                is ImageGenState.Success -> {
                    StudioCard(highlighted = true) {
                        Text(
                            text = "Preview Hasil Terbaru",
                            style = MaterialTheme.typography.titleMedium,
                            color = AnimoraGold
                        )
                        Spacer(Modifier.height(10.dp))
                        Image(
                            bitmap = genState.bitmap.asImageBitmap(),
                            contentDescription = "Hasil gambar studio",
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(draft.aspectRatio.floatRatio.coerceIn(0.56f, 1.9f))
                                .clip(RoundedCornerShape(16.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val saved = allImages.firstOrNull { it.id == genState.assetId }
                                    if (saved != null) onSendToVideo(saved)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.MovieCreation, null, Modifier.size(16.dp), tint = AnimoraCyan)
                                Spacer(Modifier.width(6.dp))
                                Text("Ke Veo", color = AnimoraCyan)
                            }
                            OutlinedButton(
                                onClick = {
                                    val saved = allImages.firstOrNull { it.id == genState.assetId }
                                    if (saved != null) onExportImage(saved)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Rounded.Download, null, Modifier.size(16.dp), tint = AnimoraGold)
                                Spacer(Modifier.width(6.dp))
                                Text("Simpan", color = AnimoraGold)
                            }
                        }
                    }
                }
                is ImageGenState.Error -> {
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
                is ImageGenState.Idle -> Unit
            }
        }

        // Gallery Header + Project Filter
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioSectionHeader(
                    title = "Galeri Gambar (${filteredImages.size})",
                    subtitle = "Mendukung gambar impor gratis & Nano Banana — siap ke Video Engine"
                )
                if (projects.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filterProjectId.isBlank(),
                            onClick = { filterProjectId = "" },
                            label = { Text("Semua") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        projects.forEach { p ->
                            FilterChip(
                                selected = filterProjectId == p.id,
                                onClick = { filterProjectId = p.id },
                                label = { Text(p.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }
        }

        if (filteredImages.isEmpty()) {
            item {
                EmptyStudioState(
                    icon = Icons.Rounded.Palette,
                    title = "Belum Ada Gambar",
                    description = "Pilih Free Mode untuk upload/impor gambar gratis atau gunakan Nano Banana (opsional berbayar)."
                )
            }
        } else {
            items(filteredImages, key = { it.id }) { img ->
                ImageAssetCard(
                    asset = img,
                    projectName = projects.firstOrNull { it.id == img.projectId }?.title.orEmpty(),
                    onRegenerate = { onRegenerateImage(img) },
                    onUseAsReference = { onUseAsReference(img) },
                    onSendToVideo = { onSendToVideo(img) },
                    onExport = { onExportImage(img) },
                    onDelete = { onDeleteImage(img) }
                )
            }
        }
    }
}

@Composable
private fun ModelStatusRow(
    modelId: String,
    label: String,
    costLabel: String,
    color: Color
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = modelId,
                style = MaterialTheme.typography.labelSmall,
                color = AnimoraTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = costLabel,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun ImageAssetCard(
    asset: ImageAsset,
    projectName: String,
    onRegenerate: () -> Unit,
    onUseAsReference: () -> Unit,
    onSendToVideo: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    val file = remember(asset.localFilePath) { File(asset.localFilePath) }
    val ratio = AspectRatioOption.fromRaw(asset.aspectRatio)
    val isFree = FreeModelRegistry.isFreeImageModel(asset.modelName, asset.mode)
    val engineLabel = FreeModelRegistry.imageEngineBadge(asset.modelName)
    StudioCard {
        if (file.exists()) {
            AsyncImage(
                model = file,
                contentDescription = asset.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio.floatRatio.coerceIn(0.65f, 1.9f))
                    .clip(RoundedCornerShape(14.dp))
                    .background(AnimoraSurfaceHighest),
                contentScale = ContentScale.Crop
            )
            Spacer(Modifier.height(10.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = asset.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        append(ratio.label)
                        append(" • ")
                        append(engineLabel)
                        if (asset.characterName.isNotBlank()) append(" • ${asset.characterName}")
                        if (projectName.isNotBlank()) append(" • $projectName")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = AnimoraTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = if (isFree) "GRATIS" else CostEstimator.formatUsd(asset.estimatedCostUsd),
                style = MaterialTheme.typography.labelSmall,
                color = if (isFree) AnimoraSuccess else AnimoraGold
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = onRegenerate,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp), tint = AnimoraSuccess)
                    Spacer(Modifier.width(4.dp))
                    Text("Ulang", color = AnimoraSuccess)
                }
                OutlinedButton(
                    onClick = onUseAsReference,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ref", color = AnimoraLavender)
                }
                OutlinedButton(
                    onClick = onSendToVideo,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.MovieCreation, null, Modifier.size(16.dp), tint = AnimoraCyan)
                    Spacer(Modifier.width(4.dp))
                    Text("Video", color = AnimoraCyan)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            IconButton(onClick = onExport) {
                Icon(Icons.Rounded.Download, "Simpan ke Pictures/AnimoraAI", tint = AnimoraGold)
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, "Hapus gambar", tint = AnimoraError)
            }
        }
    }
}
