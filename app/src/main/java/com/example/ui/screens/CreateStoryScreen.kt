package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MovieCreation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.AspectRatioOption
import com.example.data.model.CharacterSheet
import com.example.data.model.CostEstimator
import com.example.data.model.ImageModelOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.StoryLimits
import com.example.data.model.StoryProject
import com.example.data.model.StoryScene
import com.example.data.video.VideoRenderPlanner
import com.example.ui.components.AspectRatioSelector
import com.example.ui.components.GradientPrimaryButton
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
import com.example.ui.viewmodel.AutoProdState
import com.example.ui.viewmodel.StoryGenState

private val STYLE_PRESETS = listOf(
    "3D Kartun",
    "3D Pixar",
    "Donghua 3D CGI (Drama Cina AI)",
    "Dongeng Nusantara",
    "Anime Fantasi",
    "Stop-Motion Clay",
    "Watercolor Storybook"
)

@Composable
fun CreateStoryScreen(
    initialPrompt: String,
    initialSceneCount: Int = StoryLimits.DEFAULT_SCENES,
    initialMainCharacterCount: Int = StoryLimits.DEFAULT_MAIN_CHARACTERS,
    initialSupportingCharacterCount: Int = StoryLimits.DEFAULT_SUPPORTING_CHARACTERS,
    initialEnableSubtitles: Boolean = true,
    initialSceneDurationSeconds: Int = 6,
    storyState: StoryGenState,
    autoProdState: AutoProdState,
    paidIntegrationsEnabled: Boolean,
    hasByoGeminiKey: Boolean = false,
    onSaveStoryConfig: (
        sceneCount: Int,
        mainCharacterCount: Int,
        supportingCharacterCount: Int,
        enableSubtitles: Boolean,
        sceneDurationSeconds: Int
    ) -> Unit,
    onGenerateStoryOnly: (
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int,
        sceneDurationSeconds: Int,
        customCharacterName: String,
        customCharacterDescription: String
    ) -> Unit,
    onStartFreeAutoProduction: (
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int,
        enableTts: Boolean,
        enableSubtitles: Boolean,
        sceneDurationSeconds: Int,
        customCharacterName: String,
        customCharacterDescription: String
    ) -> Unit,
    onStartAutoProduction: (
        instruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int,
        imageModel: ImageModelOption
    ) -> Unit,
    onOpenProject: (String) -> Unit,
    onSendSceneToImageStudio: (StoryProject, StoryScene) -> Unit,
    onSendSceneToVideoStudio: (StoryProject, StoryScene) -> Unit,
    onOpenSettings: () -> Unit
) {
    var instruction by remember(initialPrompt) { mutableStateOf(initialPrompt) }
    var autoPickTopic by remember { mutableStateOf(initialPrompt.isBlank()) }
    var selectedStyle by remember { mutableStateOf(STYLE_PRESETS.first()) }
    var selectedRatio by remember { mutableStateOf(AspectRatioOption.RATIO_16_9) }
    var selectedImageModel by remember { mutableStateOf(ImageModelOption.NANO_BANANA_2_1) }
    var sceneCount by remember(initialSceneCount) {
        mutableIntStateOf(initialSceneCount.coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES))
    }
    var characterCount by remember(initialMainCharacterCount) {
        mutableIntStateOf(initialMainCharacterCount.coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS))
    }
    var supportingCharacterCount by remember(initialSupportingCharacterCount) {
        mutableIntStateOf(initialSupportingCharacterCount.coerceIn(StoryLimits.MIN_SUPPORTING_CHARACTERS, StoryLimits.MAX_SUPPORTING_CHARACTERS))
    }

    var autoEnableTts by remember { mutableStateOf(true) }
    var autoEnableSubtitles by remember(initialEnableSubtitles) { mutableStateOf(initialEnableSubtitles) }
    var sceneDurationSeconds by remember(initialSceneDurationSeconds) {
        mutableIntStateOf(VideoRenderPlanner.normalizeSceneDuration(initialSceneDurationSeconds))
    }
    var isCustomCharacterExpanded by remember { mutableStateOf(false) }
    var customCharacterName by remember { mutableStateOf("") }
    var customCharacterDescription by remember { mutableStateOf("") }
    var pendingMissingKeyAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var pendingMissingKeyLabel by remember { mutableStateOf("") }
    var copiedErrorFlag by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    val isBusy = storyState is StoryGenState.Generating || autoProdState is AutoProdState.Running
    val estAutoCost = (1 + sceneCount) * CostEstimator.estimateImageUsd(selectedImageModel, ImageResolutionOption.SIZE_1K)
    val estimatedTotalDurationSec = VideoRenderPlanner.estimateTotalDurationSeconds(sceneCount, sceneDurationSeconds)

    fun runWithOptionalKeyGuide(actionLabel: String, action: () -> Unit) {
        copiedErrorFlag = false
        if (hasByoGeminiKey) {
            action()
        } else {
            pendingMissingKeyLabel = actionLabel
            pendingMissingKeyAction = action
        }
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
                        hasByoGeminiKey -> "GEMINI-2.5-FLASH (BYO KEY • Rp 0)"
                        paidIntegrationsEnabled -> "GEMINI FREE + PRO MEDIA"
                        else -> "FREE ENGINE ACTIVE (Rp 0)"
                    },
                    color = if (paidIntegrationsEnabled && !hasByoGeminiKey) AnimoraGold else AnimoraSuccess,
                    containerColor = if (paidIntegrationsEnabled && !hasByoGeminiKey) AnimoraGoldContainer else AnimoraSuccessContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.story_title),
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.story_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AnimoraTextMuted
                )
            }
        }

        // Auto Topic & One-Prompt Card
        item {
            StudioCard(highlighted = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AI Pilih Topik Otomatis",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Gemini menentukan ide cerita segar berbahasa Indonesia.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AnimoraTextMuted
                        )
                    }
                    Switch(
                        checked = autoPickTopic,
                        onCheckedChange = { autoPickTopic = it },
                        modifier = Modifier.testTag("auto_pick_topic_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AnimoraViolet
                        )
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedTextField(
                    value = instruction,
                    onValueChange = {
                        instruction = it
                        if (it.isNotBlank()) autoPickTopic = false
                    },
                    label = { Text("Instruksi / Ide Cerita (Opsional jika otomatis)") },
                    placeholder = { Text("Contoh: Kisah robot kecil dan kucing kampung mencari bintang jatuh di Yogyakarta...") },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_instruction_input"),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AnimoraViolet,
                        unfocusedBorderColor = AnimoraBorder,
                        focusedContainerColor = AnimoraSurface,
                        unfocusedContainerColor = AnimoraSurface
                    ),
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }

        // Visual Style, Aspect Ratio, Sliders
        item {
            StudioCard(contentPadding = PaddingValues(vertical = 16.dp)) {
                Text(
                    text = "Gaya Visual Kartun",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("visual_style_chips_row"),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(STYLE_PRESETS) { preset ->
                        FilterChip(
                            selected = selectedStyle == preset,
                            onClick = { selectedStyle = preset },
                            label = {
                                Text(
                                    text = preset,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AnimoraPrimaryDeep,
                                selectedLabelColor = Color.White,
                                containerColor = AnimoraSurface,
                                labelColor = AnimoraLavender
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedStyle == preset,
                                borderColor = AnimoraBorder,
                                selectedBorderColor = AnimoraViolet
                            )
                        )
                    }
                }

                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "Rasio Video & Gambar",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(8.dp))
                    AspectRatioSelector(
                        selected = selectedRatio,
                        onSelect = { selectedRatio = it }
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Jumlah Adegan (1–10)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$sceneCount adegan",
                            style = MaterialTheme.typography.labelMedium,
                            color = AnimoraLavender,
                            modifier = Modifier.testTag("scene_count_label")
                        )
                    }
                    Slider(
                        value = sceneCount.toFloat(),
                        onValueChange = { sceneCount = it.toInt().coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES) },
                        onValueChangeFinished = {
                            onSaveStoryConfig(
                                sceneCount,
                                characterCount,
                                supportingCharacterCount,
                                autoEnableSubtitles,
                                sceneDurationSeconds
                            )
                        },
                        valueRange = StoryLimits.MIN_SCENES.toFloat()..StoryLimits.MAX_SCENES.toFloat(),
                        steps = 8,
                        modifier = Modifier.testTag("scene_count_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = AnimoraLavender,
                            activeTrackColor = AnimoraViolet
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Karakter Utama (1–10)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$characterCount utama",
                            style = MaterialTheme.typography.labelMedium,
                            color = AnimoraGold,
                            modifier = Modifier.testTag("main_character_count_label")
                        )
                    }
                    Slider(
                        value = characterCount.toFloat(),
                        onValueChange = { characterCount = it.toInt().coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS) },
                        onValueChangeFinished = {
                            onSaveStoryConfig(
                                sceneCount,
                                characterCount,
                                supportingCharacterCount,
                                autoEnableSubtitles,
                                sceneDurationSeconds
                            )
                        },
                        valueRange = StoryLimits.MIN_MAIN_CHARACTERS.toFloat()..StoryLimits.MAX_MAIN_CHARACTERS.toFloat(),
                        steps = 8,
                        modifier = Modifier.testTag("main_character_count_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = AnimoraGold,
                            activeTrackColor = AnimoraGold
                        )
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Karakter Pendukung (0–10)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$supportingCharacterCount pendukung",
                            style = MaterialTheme.typography.labelMedium,
                            color = AnimoraCyan,
                            modifier = Modifier.testTag("supporting_character_count_label")
                        )
                    }
                    Slider(
                        value = supportingCharacterCount.toFloat(),
                        onValueChange = {
                            supportingCharacterCount = it.toInt().coerceIn(
                                StoryLimits.MIN_SUPPORTING_CHARACTERS,
                                StoryLimits.MAX_SUPPORTING_CHARACTERS
                            )
                        },
                        onValueChangeFinished = {
                            onSaveStoryConfig(
                                sceneCount,
                                characterCount,
                                supportingCharacterCount,
                                autoEnableSubtitles,
                                sceneDurationSeconds
                            )
                        },
                        valueRange = StoryLimits.MIN_SUPPORTING_CHARACTERS.toFloat()..StoryLimits.MAX_SUPPORTING_CHARACTERS.toFloat(),
                        steps = 9,
                        modifier = Modifier.testTag("supporting_character_count_slider"),
                        colors = SliderDefaults.colors(
                            thumbColor = AnimoraCyan,
                            activeTrackColor = AnimoraCyan
                        )
                    )
                }
            }
        }

        // Optional Expandable Custom Main Character Card (Part 2 continuity)
        item {
            val hasCustomChar = customCharacterName.isNotBlank() || customCharacterDescription.isNotBlank()
            StudioCard(contentPadding = PaddingValues(0.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable { isCustomCharacterExpanded = !isCustomCharacterExpanded }
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .testTag("custom_character_toggle_header"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = if (hasCustomChar) AnimoraGold else AnimoraLavender,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Kustom Karakter (Opsional)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (hasCustomChar) {
                                    "Aktif: ${customCharacterName.ifBlank { "Deskripsi kustom" }}"
                                } else {
                                    "Pertahankan tokoh untuk Part 2 / cerita bersambung."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (hasCustomChar) AnimoraGold else AnimoraTextMuted
                            )
                        }
                    }
                    Icon(
                        imageVector = if (isCustomCharacterExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (isCustomCharacterExpanded) "Tutup kustom karakter" else "Buka kustom karakter",
                        tint = AnimoraLavender
                    )
                }

                AnimatedVisibility(visible = isCustomCharacterExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        HorizontalDivider(color = AnimoraBorder.copy(alpha = 0.6f))
                        OutlinedTextField(
                            value = customCharacterName,
                            onValueChange = { customCharacterName = it },
                            label = { Text("Nama Karakter Utama") },
                            placeholder = { Text("Contoh: Xiao Lin atau Bima") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_character_name_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AnimoraViolet,
                                unfocusedBorderColor = AnimoraBorder,
                                focusedContainerColor = AnimoraSurface,
                                unfocusedContainerColor = AnimoraSurface
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = customCharacterDescription,
                            onValueChange = { customCharacterDescription = it },
                            label = { Text("Deskripsi Singkat Karakter Utama") },
                            placeholder = { Text("Contoh: Pemuda berambut hitam panjang, jubah ungu tua dengan aksen emas, tenang & pemberani...") },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("custom_character_desc_input"),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AnimoraViolet,
                                unfocusedBorderColor = AnimoraBorder,
                                focusedContainerColor = AnimoraSurface,
                                unfocusedContainerColor = AnimoraSurface
                            ),
                            shape = RoundedCornerShape(14.dp)
                        )
                        Text(
                            text = "Biarkan kosong agar Gemini membuat karakter utama secara otomatis.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AnimoraTextMuted
                        )
                    }
                }
            }
        }

        // Action Buttons (Short-Video Controls + 100% Free One-Click Auto Production + Story Only + Optional Pro)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = AnimoraSurface,
                    border = BorderStroke(1.dp, AnimoraBorder)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // TTS Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Narasi Suara Otomatis (TTS Indonesia)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "Sertakan suara narasi Bahasa Indonesia di video MP4 lokal.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AnimoraTextMuted
                                )
                            }
                            Switch(
                                checked = autoEnableTts,
                                onCheckedChange = { autoEnableTts = it },
                                modifier = Modifier.testTag("auto_tts_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AnimoraSuccess
                                )
                            )
                        }

                        HorizontalDivider(color = AnimoraBorder.copy(alpha = 0.55f))

                        // Subtitle Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Subtitles,
                                    contentDescription = null,
                                    tint = AnimoraLavender,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = "Subtitle Otomatis",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                    Text(
                                        text = "Tampilkan teks dialog/narasi pada video MP4 lokal.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AnimoraTextMuted
                                    )
                                }
                            }
                            Switch(
                                checked = autoEnableSubtitles,
                                onCheckedChange = { enabled ->
                                    autoEnableSubtitles = enabled
                                    onSaveStoryConfig(
                                        sceneCount,
                                        characterCount,
                                        supportingCharacterCount,
                                        enabled,
                                        sceneDurationSeconds
                                    )
                                },
                                modifier = Modifier.testTag("auto_subtitle_switch"),
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AnimoraViolet
                                )
                            )
                        }

                        HorizontalDivider(color = AnimoraBorder.copy(alpha = 0.55f))

                        // Scene Duration Chips (4s, 6s, 8s)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Timer,
                                    contentDescription = null,
                                    tint = AnimoraCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Durasi per Adegan",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = "Total ±$estimatedTotalDurationSec dtk",
                                style = MaterialTheme.typography.labelMedium,
                                color = AnimoraCyan,
                                modifier = Modifier.testTag("estimated_total_duration_label")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            VideoRenderPlanner.ALLOWED_SCENE_DURATIONS_SEC.forEach { sec ->
                                val selected = sceneDurationSeconds == sec
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        sceneDurationSeconds = sec
                                        onSaveStoryConfig(
                                            sceneCount,
                                            characterCount,
                                            supportingCharacterCount,
                                            autoEnableSubtitles,
                                            sec
                                        )
                                    },
                                    label = { Text("${sec}s", maxLines = 1) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("scene_duration_chip_${sec}s"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AnimoraPrimaryDeep,
                                        selectedLabelColor = Color.White,
                                        containerColor = AnimoraSurfaceHighest,
                                        labelColor = AnimoraLavender
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = selected,
                                        borderColor = AnimoraBorder,
                                        selectedBorderColor = AnimoraCyan
                                    )
                                )
                            }
                        }
                    }
                }

                GradientPrimaryButton(
                    text = stringResource(R.string.story_auto_produce_btn),
                    icon = Icons.Rounded.Bolt,
                    enabled = !isBusy,
                    loading = autoProdState is AutoProdState.Running,
                    testTag = "auto_produce_free_button",
                    onClick = {
                        runWithOptionalKeyGuide("Generate Kartun Otomatis (GRATIS)") {
                            onStartFreeAutoProduction(
                                instruction,
                                autoPickTopic,
                                selectedStyle,
                                selectedRatio,
                                sceneCount,
                                characterCount,
                                supportingCharacterCount,
                                autoEnableTts,
                                autoEnableSubtitles,
                                sceneDurationSeconds,
                                customCharacterName,
                                customCharacterDescription
                            )
                        }
                    }
                )

                OutlinedButton(
                    onClick = {
                        runWithOptionalKeyGuide("Buat Cerita & Storyboard (GRATIS)") {
                            onGenerateStoryOnly(
                                instruction,
                                autoPickTopic,
                                selectedStyle,
                                selectedRatio,
                                sceneCount,
                                characterCount,
                                supportingCharacterCount,
                                sceneDurationSeconds,
                                customCharacterName,
                                customCharacterDescription
                            )
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("generate_story_only_button"),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, AnimoraViolet)
                ) {
                    Icon(Icons.Rounded.EditNote, null, Modifier.size(18.dp), tint = AnimoraLavender)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.story_generate_btn),
                        color = AnimoraLavender,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                if (paidIntegrationsEnabled) {
                    OutlinedButton(
                        onClick = {
                            onStartAutoProduction(
                                instruction, autoPickTopic, selectedStyle, selectedRatio,
                                sceneCount, characterCount, supportingCharacterCount, selectedImageModel
                            )
                        },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("auto_produce_button"),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, AnimoraGold)
                    ) {
                        Icon(Icons.Rounded.Bolt, null, Modifier.size(18.dp), tint = AnimoraGold)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Mode Pro: Nano Banana (${CostEstimator.formatUsd(estAutoCost)})",
                            color = AnimoraGold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                } else {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = AnimoraSuccessContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, AnimoraSuccess.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = AnimoraSuccess, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Pipeline Otomatis 100% Gratis (Rp 0)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = AnimoraSuccess
                                )
                            }
                            Text(
                                text = "1) Gemini menyusun cerita & karakter terkunci → 2) Free Image Engine (Gemini Free / Pollinations) menggambar tiap adegan → 3) Local MP4 Renderer merangkai video bersuara di HP.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (!hasByoGeminiKey) {
                                OutlinedButton(
                                    onClick = onOpenSettings,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("story_open_settings_mode_button"),
                                    border = BorderStroke(1.dp, AnimoraSuccess.copy(alpha = 0.65f))
                                ) {
                                    Icon(Icons.Rounded.Settings, null, Modifier.size(16.dp), tint = AnimoraSuccess)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Isi API Key Gratis (Opsional) di Settings", color = AnimoraSuccess)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live Progress Cards
        item {
            AnimatedVisibility(visible = storyState is StoryGenState.Generating) {
                if (storyState is StoryGenState.Generating) {
                    StudioCard(highlighted = true) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = AnimoraGold)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = storyState.phase,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                if (storyState.streamedChars > 0) {
                                    Text(
                                        text = "${storyState.streamedChars} karakter naskah diterima...",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AnimoraLavender
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = AnimoraViolet,
                            trackColor = AnimoraSurfaceHighest
                        )
                    }
                }
            }

            AnimatedVisibility(visible = autoProdState is AutoProdState.Running) {
                if (autoProdState is AutoProdState.Running) {
                    StudioCard(highlighted = true) {
                        Text(
                            text = autoProdState.stepLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = AnimoraGold
                        )
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { autoProdState.progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = AnimoraGold,
                            trackColor = AnimoraSurfaceHighest
                        )
                    }
                }
            }

            if (autoProdState is AutoProdState.Completed) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = AnimoraSuccessContainer,
                    border = BorderStroke(1.dp, AnimoraSuccess.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CheckCircle, null, tint = AnimoraSuccess, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Produksi Otomatis Selesai",
                                style = MaterialTheme.typography.titleSmall,
                                color = AnimoraSuccess
                            )
                        }
                        Text(
                            text = autoProdState.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Button(
                            onClick = { onOpenProject(autoProdState.projectId) },
                            colors = ButtonDefaults.buttonColors(containerColor = AnimoraSuccess, contentColor = Color(0xFF03231A)),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text("Buka Proyek Lengkap")
                        }
                    }
                }
            }

            if (storyState is StoryGenState.Error) {
                TechnicalErrorCard(
                    title = "Detail Error Cerita (Teknis)",
                    message = storyState.message,
                    copied = copiedErrorFlag,
                    onCopy = {
                        clipboard.setText(AnnotatedString(storyState.message))
                        copiedErrorFlag = true
                    },
                    onOpenSettings = onOpenSettings
                )
            }

            if (autoProdState is AutoProdState.PartialOrError) {
                TechnicalErrorCard(
                    title = "Detail Error Produksi Otomatis (Teknis)",
                    message = autoProdState.message,
                    copied = copiedErrorFlag,
                    onCopy = {
                        clipboard.setText(AnnotatedString(autoProdState.message))
                        copiedErrorFlag = true
                    },
                    onOpenSettings = onOpenSettings
                )
            }
        }

        // Generated Story Preview
        if (storyState is StoryGenState.Success) {
            val project = storyState.project
            item {
                StudioSectionHeader(
                    title = project.title,
                    subtitle = "${project.topic} • Tersimpan di Pustaka",
                    actionLabel = "Detail",
                    onActionClick = { onOpenProject(storyState.projectId) }
                )
            }
            item {
                StudioCard {
                    Text(
                        text = project.premise,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Narasi Indonesia",
                        style = MaterialTheme.typography.titleSmall,
                        color = AnimoraGold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = project.narration,
                        style = MaterialTheme.typography.bodySmall,
                        color = AnimoraLavender
                    )
                    if (project.characters.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Karakter Utama (${project.characters.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = AnimoraGold
                        )
                        Spacer(Modifier.height(6.dp))
                        project.characters.forEach { ch ->
                            CompactCharacterPreviewRow(ch = ch, accent = AnimoraGold)
                        }
                    }
                    if (project.supportingCharacters.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "Karakter Pendukung (${project.supportingCharacters.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = AnimoraCyan
                        )
                        Spacer(Modifier.height(6.dp))
                        project.supportingCharacters.forEach { ch ->
                            CompactCharacterPreviewRow(ch = ch, accent = AnimoraCyan)
                        }
                    }
                }
            }
            items(project.scenes) { scene ->
                StudioCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Adegan ${scene.sceneNumber}: ${scene.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${scene.durationSeconds}s",
                            style = MaterialTheme.typography.labelSmall,
                            color = AnimoraCyan
                        )
                    }
                    if (scene.description.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = scene.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (scene.charactersPresent.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Karakter: ${scene.charactersPresent.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AnimoraGold
                        )
                    }
                    if (scene.narration.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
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
                            color = AnimoraTextMuted
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSendSceneToImageStudio(project, scene) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.Palette, null, Modifier.size(16.dp), tint = AnimoraLavender)
                            Spacer(Modifier.width(6.dp))
                            Text("Visual", color = AnimoraLavender)
                        }
                        OutlinedButton(
                            onClick = { onSendSceneToVideoStudio(project, scene) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Rounded.MovieCreation, null, Modifier.size(16.dp), tint = AnimoraCyan)
                            Spacer(Modifier.width(6.dp))
                            Text("Veo", color = AnimoraCyan)
                        }
                    }
                }
            }
        }
    }

    val pendingAction = pendingMissingKeyAction
    if (pendingAction != null) {
        AlertDialog(
            onDismissRequest = { pendingMissingKeyAction = null },
            containerColor = AnimoraSurface,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Key,
                    contentDescription = null,
                    tint = AnimoraGold
                )
            },
            title = {
                Text(
                    text = "API Key Gratis Belum Diisi",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            },
            text = {
                Text(
                    text = "Untuk hasil '$pendingMissingKeyLabel' yang paling stabil (model free-tier gemini-2.5-flash, Rp 0 tanpa kartu kredit), Anda disarankan menempelkan API Key gratis dari aistudio.google.com di menu Settings.\n\nAnda juga tetap bisa melanjutkan sekarang menggunakan engine fallback gratis bawaan + Pollinations Free.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AnimoraLavender
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingMissingKeyAction = null
                        onOpenSettings()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("missing_key_open_settings_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AnimoraViolet,
                        contentColor = Color.White
                    )
                ) {
                    Text("Isi API Key")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        pendingMissingKeyAction = null
                        pendingAction()
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("missing_key_continue_free_button")
                ) {
                    Text("Lanjut Mode Gratis", color = AnimoraSuccess)
                }
            }
        )
    }
}

@Composable
private fun CompactCharacterPreviewRow(
    ch: CharacterSheet,
    accent: Color
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Person, null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = "${ch.name} • ${ch.role}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        val details = listOfNotNull(
            ch.physicalDescription.takeIf { it.isNotBlank() }?.let { "Fisik: $it" },
            ch.colorPalette.takeIf { it.isNotBlank() }?.let { "Warna: $it" },
            ch.clothing.takeIf { it.isNotBlank() }?.let { "Pakaian: $it" },
            ch.personality.takeIf { it.isNotBlank() }?.let { "Sifat: $it" }
        )
        if (details.isNotEmpty()) {
            Text(
                text = details.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = AnimoraTextMuted,
                modifier = Modifier.padding(start = 22.dp, top = 2.dp)
            )
        }
        if (ch.visualPrompt.isNotBlank()) {
            Text(
                text = "Lock Prompt: ${ch.visualPrompt}",
                style = MaterialTheme.typography.labelSmall,
                color = AnimoraLavender.copy(alpha = 0.85f),
                modifier = Modifier.padding(start = 22.dp, top = 2.dp)
            )
        }
    }
}

@Composable
private fun TechnicalErrorCard(
    title: String,
    message: String,
    copied: Boolean,
    onCopy: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("story_technical_error_card"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        border = BorderStroke(1.dp, AnimoraError.copy(alpha = 0.65f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = AnimoraError,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF1A0A14)
            ) {
                SelectionContainer {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = Color(0xFFFFD8DE),
                        modifier = Modifier
                            .padding(10.dp)
                            .testTag("story_technical_error_text")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("copy_error_button"),
                    border = BorderStroke(1.dp, AnimoraError.copy(alpha = 0.7f))
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (copied) "Tersalin" else "Salin Error",
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        maxLines = 1
                    )
                }
                Button(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("error_open_settings_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AnimoraViolet,
                        contentColor = Color.White
                    )
                ) {
                    Icon(Icons.Rounded.Settings, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Isi API Key", maxLines = 1)
                }
            }
        }
    }
}
