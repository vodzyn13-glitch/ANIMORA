package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class AspectRatioOption(val label: String, val apiValue: String, val floatRatio: Float) {
    RATIO_9_16("9:16", "9:16", 9f / 16f),
    RATIO_16_9("16:9", "16:9", 16f / 9f),
    RATIO_1_1("1:1", "1:1", 1f);

    companion object {
        fun fromRaw(raw: String): AspectRatioOption =
            entries.firstOrNull { it.name == raw } ?: RATIO_16_9
    }
}

enum class ProjectStatus(val label: String) {
    DRAFT("Draf"),
    STORY_READY("Cerita Siap"),
    ASSETS_READY("Aset Visual Siap"),
    COMPLETED("Selesai");

    companion object {
        fun fromRaw(raw: String): ProjectStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT
    }
}

enum class ImageEngineMode(val label: String, val shortLabel: String, val subtitle: String, val isFree: Boolean) {
    GEMINI_FREE(
        "Gemini Free Image",
        "Gemini Free",
        "Google AI Studio free tier (BYO API Key, fallback otomatis ke Pollinations)",
        true
    ),
    POLLINATIONS_FREE(
        "Pollinations Free",
        "Pollinations",
        "Generator gambar gratis tanpa API Key (Rp 0)",
        true
    ),
    FREE_IMPORT(
        "Upload / Impor",
        "Impor",
        "Upload gambar sendiri atau hasil generator eksternal (Rp 0)",
        true
    ),
    PREMIUM_NANO_BANANA(
        "Nano Banana (Pro/Paid)",
        "Pro / Paid",
        "Model berbayar Firebase AI Logic (membutuhkan billing aktif)",
        false
    )
}

enum class VideoStudioEngineTab(val label: String) {
    FREE_LOCAL_MP4("Free MP4 Lokal"),
    VEO_PRO("Veo Pro (Opsional)")
}

enum class ImageStudioMode(val label: String, val hint: String) {
    TEXT_TO_IMAGE("Teks ke Gambar", "Jelaskan adegan, karakter, pencahayaan, dan gaya kartun."),
    IMAGE_EDIT("Edit Gambar", "Pilih gambar lalu tulis instruksi perubahan yang diinginkan."),
    CHARACTER_REF("Ref. Karakter", "Jaga konsistensi wajah/kostum dari foto atau gambar karakter."),
    IMAGE_REF("Ref. Gambar", "Gunakan gambar referensi sebagai komposisi atau gaya visual."),
    FREE_IMPORT("Upload / Impor", "Unggah gambar lokal atau hasil generator eksternal gratis.");

    companion object {
        fun fromRaw(raw: String): ImageStudioMode =
            entries.firstOrNull { it.name == raw } ?: TEXT_TO_IMAGE
    }
}

object StoryLimits {
    const val MIN_SCENES = 1
    const val MAX_SCENES = 10
    const val DEFAULT_SCENES = 9
    const val MIN_MAIN_CHARACTERS = 1
    const val MAX_MAIN_CHARACTERS = 10
    const val DEFAULT_MAIN_CHARACTERS = 2
    const val MIN_SUPPORTING_CHARACTERS = 0
    const val MAX_SUPPORTING_CHARACTERS = 10
    const val DEFAULT_SUPPORTING_CHARACTERS = 0
}

enum class ImageModelOption(
    val modelId: String,
    val displayName: String,
    val badge: String,
    val baseCostUsd: Double
) {
    NANO_BANANA_2_1("gemini-nano-banana-2.1", "Nano Banana 2.1", "Default • Cepat", 0.039),
    NANO_BANANA_PRO("gemini-3-pro-image", "Nano Banana Pro", "Studio HD", 0.08),
    NANO_BANANA_LITE("gemini-3.1-flash-lite-image", "Nano Banana Lite", "Hemat Biaya", 0.02),
    IMAGEN_3("imagen-3.0-generate-002", "Imagen 3 Ultra", "Pro / Paid", 0.04);

    companion object {
        fun fromModelId(id: String): ImageModelOption =
            entries.firstOrNull { it.modelId == id } ?: NANO_BANANA_2_1
    }
}

enum class ImageResolutionOption(val label: String, val costMultiplier: Double) {
    SIZE_1K("1K", 1.0),
    SIZE_2K("2K", 1.6),
    SIZE_4K("4K", 2.4);

    companion object {
        fun fromRaw(raw: String): ImageResolutionOption =
            entries.firstOrNull { it.name == raw } ?: SIZE_1K
    }
}

enum class VideoStudioMode(val label: String) {
    TEXT_TO_VIDEO("Teks ke Video"),
    IMAGE_TO_VIDEO("Gambar ke Video");

    companion object {
        fun fromRaw(raw: String): VideoStudioMode =
            entries.firstOrNull { it.name == raw } ?: TEXT_TO_VIDEO
    }
}

enum class VeoModelOption(
    val modelId: String,
    val displayName: String,
    val badge: String,
    val costPerSecondUsd: Double
) {
    VEO_2_0("veo-2.0-generate-001", "Veo 2.0", "API Pro", 0.35),
    VEO_3_1_FAST("veo-3.1-fast-generate-001", "Veo 3.1 Fast", "Cepat", 0.15),
    VEO_3_1_LITE("veo-3.1-lite-generate-001", "Veo 3.1 Lite", "Ekonomis", 0.10),
    VEO_3_1("veo-3.1-generate-001", "Veo 3.1 Studio", "Sinematik", 0.35);

    companion object {
        fun fromModelId(id: String): VeoModelOption =
            entries.firstOrNull { it.modelId == id } ?: VEO_2_0
    }
}

object FreeModelRegistry {
    const val LOCAL_IMPORT_FREE = "local-import-free"
    const val GEMINI_FREE_IMAGE = "gemini-2.5-flash-image"
    const val GEMINI_FREE_IMAGE_FALLBACK = "gemini-2.0-flash-exp-image-generation"
    const val POLLINATIONS_FREE = "pollinations-ai-free"
    const val LOCAL_VIDEO_FREE = "local-mediacodec-free"

    fun isFreeImageModel(modelName: String, mode: String = ""): Boolean =
        modelName == LOCAL_IMPORT_FREE ||
            modelName == GEMINI_FREE_IMAGE ||
            modelName == GEMINI_FREE_IMAGE_FALLBACK ||
            modelName == POLLINATIONS_FREE ||
            mode == ImageStudioMode.FREE_IMPORT.name

    fun imageEngineBadge(modelName: String): String = when (modelName) {
        GEMINI_FREE_IMAGE, GEMINI_FREE_IMAGE_FALLBACK -> "GEMINI FREE"
        POLLINATIONS_FREE -> "POLLINATIONS FREE"
        LOCAL_IMPORT_FREE -> "IMPOR GRATIS"
        else -> "PRO / PAID"
    }

    fun isFreeLocalVideo(modelName: String): Boolean = modelName == LOCAL_VIDEO_FREE
}

enum class VideoResolutionOption(val label: String, val apiValue: String, val multiplier: Double) {
    RES_720P("720p", "720p", 1.0),
    RES_1080P("1080p", "1080p", 1.35),
    RES_4K("4K", "4k", 2.0);

    companion object {
        fun fromRaw(raw: String): VideoResolutionOption =
            entries.firstOrNull { it.name == raw } ?: RES_720P
    }
}

enum class VideoJobStatus(val label: String) {
    DRAFT_SPEC("Siap Kirim"),
    DEMO_SPEC("Spec Demo"),
    QUEUED("Dalam Antrian"),
    PROCESSING("Merender"),
    SUCCEEDED("Selesai"),
    FAILED("Gagal");

    companion object {
        fun fromRaw(raw: String): VideoJobStatus =
            entries.firstOrNull { it.name == raw } ?: DRAFT_SPEC
    }
}

object CostEstimator {
    fun estimateStoryUsd(): Double = 0.0

    fun estimateImageUsd(model: ImageModelOption, resolution: ImageResolutionOption): Double =
        (model.baseCostUsd * resolution.costMultiplier).coerceAtLeast(0.01)

    fun estimateVideoUsd(
        model: VeoModelOption,
        resolution: VideoResolutionOption,
        durationSeconds: Int
    ): Double = (model.costPerSecondUsd * durationSeconds * resolution.multiplier).coerceAtLeast(0.10)

    fun formatUsd(amount: Double): String = String.format(java.util.Locale.US, "$%.3f", amount)
    fun formatIdrApprox(amountUsd: Double): String {
        val idr = (amountUsd * 16_200.0).toLong()
        return "≈ Rp %,d".format(java.util.Locale("id", "ID"), idr)
    }
}

@Keep
@IgnoreExtraProperties
data class CharacterSheet(
    val name: String = "",
    val role: String = "",
    val category: String = "UTAMA",
    val physicalDescription: String = "",
    val colorPalette: String = "",
    val clothing: String = "",
    val personality: String = "",
    val visualPrompt: String = "",
    val voiceTone: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "name" to name.take(120),
        "role" to role.take(120),
        "category" to category.take(30),
        "physicalDescription" to physicalDescription.take(400),
        "colorPalette" to colorPalette.take(200),
        "clothing" to clothing.take(300),
        "personality" to personality.take(300),
        "visualPrompt" to visualPrompt.take(800),
        "voiceTone" to voiceTone.take(200)
    )

    fun toConsistencyLockLine(): String = buildString {
        append(name.ifBlank { "Karakter" })
        if (role.isNotBlank()) append(" ($role)")
        val details = listOfNotNull(
            physicalDescription.takeIf { it.isNotBlank() }?.let { "fisik: $it" },
            colorPalette.takeIf { it.isNotBlank() }?.let { "warna: $it" },
            clothing.takeIf { it.isNotBlank() }?.let { "pakaian: $it" }
        )
        if (details.isNotEmpty()) append(" — ${details.joinToString(", ")}")
    }
}

@Keep
@IgnoreExtraProperties
data class StoryScene(
    val sceneNumber: Long = 1L,
    val title: String = "",
    val description: String = "",
    val charactersPresent: List<String> = emptyList(),
    val narration: String = "",
    val dialogue: String = "",
    val imagePrompt: String = "",
    val videoPrompt: String = "",
    val durationSeconds: Long = 8L,
    val imageAssetId: String = "",
    val videoAssetId: String = ""
) {
    fun toMap(): Map<String, Any> = mapOf(
        "sceneNumber" to sceneNumber.coerceIn(1L, 50L),
        "title" to title.take(120),
        "description" to description.take(600),
        "charactersPresent" to charactersPresent.take(20).map { it.take(120) },
        "narration" to narration.take(1400),
        "dialogue" to dialogue.take(1400),
        "imagePrompt" to imagePrompt.take(1400),
        "videoPrompt" to videoPrompt.take(1400),
        "durationSeconds" to durationSeconds.coerceIn(4L, 16L),
        "imageAssetId" to imageAssetId.take(128),
        "videoAssetId" to videoAssetId.take(128)
    )
}

@Keep
@IgnoreExtraProperties
data class StoryProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val topic: String = "",
    val premise: String = "",
    val style: String = "3D Kartun",
    val aspectRatio: String = AspectRatioOption.RATIO_16_9.name,
    val status: String = ProjectStatus.DRAFT.name,
    val narration: String = "",
    val dialogueSummary: String = "",
    val environment: String = "",
    val characters: List<CharacterSheet> = emptyList(),
    val supportingCharacters: List<CharacterSheet> = emptyList(),
    val scenes: List<StoryScene> = emptyList(),
    val coverImagePath: String = "",
    val imageCount: Long = 0L,
    val videoCount: Long = 0L,
    val estimatedCostUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ImageAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val prompt: String = "",
    val mode: String = ImageStudioMode.TEXT_TO_IMAGE.name,
    val modelName: String = ImageModelOption.NANO_BANANA_2_1.modelId,
    val aspectRatio: String = AspectRatioOption.RATIO_16_9.name,
    val resolution: String = ImageResolutionOption.SIZE_1K.name,
    val localFilePath: String = "",
    val characterName: String = "",
    val sceneNumber: Long = 0L,
    val estimatedCostUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VideoAsset(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val prompt: String = "",
    val mode: String = VideoStudioMode.TEXT_TO_VIDEO.name,
    val modelName: String = VeoModelOption.VEO_3_1_FAST.modelId,
    val aspectRatio: String = AspectRatioOption.RATIO_16_9.name,
    val resolution: String = VideoResolutionOption.RES_720P.name,
    val durationSeconds: Long = 8L,
    val status: String = VideoJobStatus.DRAFT_SPEC.name,
    val progressPercent: Long = 0L,
    val operationName: String = "",
    val videoUri: String = "",
    val localFilePath: String = "",
    val sourceImagePath: String = "",
    val errorMessage: String = "",
    val estimatedCostUsd: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class GeneratedStoryResult(
    val title: String,
    val topic: String,
    val premise: String,
    val environment: String,
    val fullNarration: String,
    val dialogueSummary: String,
    val characters: List<CharacterSheet>,
    val supportingCharacters: List<CharacterSheet> = emptyList(),
    val scenes: List<StoryScene>
)
