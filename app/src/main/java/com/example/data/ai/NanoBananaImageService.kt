package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.ImageModelOption
import com.example.data.model.ImageResolutionOption
import com.example.data.model.ImageStudioMode
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.withTimeout

private const val TAG = "NanoBananaImageService"
private const val IMAGE_TIMEOUT_MS = 60_000L

class NanoBananaImageService {

    private fun toSdkAspectRatio(ratio: AspectRatioOption): AspectRatio = when (ratio) {
        AspectRatioOption.RATIO_9_16 -> AspectRatio.PORTRAIT_9x16
        AspectRatioOption.RATIO_16_9 -> AspectRatio.LANDSCAPE_16x9
        AspectRatioOption.RATIO_1_1 -> AspectRatio.SQUARE_1x1
    }

    private fun toSdkImageSize(resolution: ImageResolutionOption): ImageSize = when (resolution) {
        ImageResolutionOption.SIZE_1K -> ImageSize.SIZE_1K
        ImageResolutionOption.SIZE_2K -> ImageSize.SIZE_2K
        ImageResolutionOption.SIZE_4K -> ImageSize.SIZE_4K
    }

    private fun createModel(
        modelOption: ImageModelOption,
        aspectRatio: AspectRatioOption,
        resolution: ImageResolutionOption
    ): GenerativeModel {
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(toSdkAspectRatio(aspectRatio))
                .setImageSize(toSdkImageSize(resolution))
                .build()
        }
        return Firebase.ai.generativeModel(
            modelName = modelOption.modelId,
            generationConfig = config
        )
    }

    suspend fun generateImage(
        prompt: String,
        mode: ImageStudioMode,
        modelOption: ImageModelOption,
        aspectRatio: AspectRatioOption,
        resolution: ImageResolutionOption,
        referenceBitmap: Bitmap? = null,
        characterName: String = ""
    ): Bitmap {
        val model = createModel(modelOption, aspectRatio, resolution)

        val finalPrompt = when (mode) {
            ImageStudioMode.TEXT_TO_IMAGE -> prompt
            ImageStudioMode.IMAGE_EDIT -> "Edit this image carefully according to this instruction while keeping clean cartoon storytelling quality: $prompt"
            ImageStudioMode.CHARACTER_REF -> {
                val charLabel = characterName.ifBlank { "the character" }
                "Use the attached image strictly as the character reference for $charLabel. Keep exact facial features, hair, outfit colors, and proportions consistent. Scene: $prompt"
            }
            ImageStudioMode.IMAGE_REF -> "Use the attached image as visual composition, lighting, and art-style reference. Create: $prompt"
            ImageStudioMode.FREE_IMPORT -> throw IllegalArgumentException("Mode Upload / Impor tidak memanggil Nano Banana.")
        }

        return withTimeout(IMAGE_TIMEOUT_MS) {
            val response = if (referenceBitmap != null && mode != ImageStudioMode.TEXT_TO_IMAGE) {
                model.generateContent(
                    content {
                        image(referenceBitmap)
                        text(finalPrompt)
                    }
                )
            } else {
                model.generateContent(finalPrompt)
            }

            val bitmap = response.candidates
                .firstOrNull()
                ?.content
                ?.parts
                ?.filterIsInstance<ImagePart>()
                ?.firstOrNull()
                ?.image

            if (bitmap == null) {
                Log.w(TAG, "Model ${modelOption.modelId} returned no ImagePart")
                throw IllegalStateException(
                    "Model ${modelOption.displayName} tidak mengembalikan gambar. Coba perjelas prompt atau periksa ketersediaan kuota layanan."
                )
            }
            bitmap
        }
    }
}
