package com.example.data.ai

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.example.core.FreeImageEnginePreference
import com.example.data.model.AspectRatioOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val IMG_TAG = "FreeImageEngineService"
private const val GEMINI_IMG_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
const val MODEL_GEMINI_FREE_IMAGE = "gemini-2.5-flash-image"
const val MODEL_GEMINI_FREE_IMAGE_FALLBACK = "gemini-2.0-flash-exp-image-generation"
const val MODEL_POLLINATIONS_FREE = "pollinations-ai-free"

object PollinationsUrlBuilder {
    fun dimensionsFor(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
        AspectRatioOption.RATIO_9_16 -> 720 to 1280
        AspectRatioOption.RATIO_16_9 -> 1280 to 720
        AspectRatioOption.RATIO_1_1 -> 1024 to 1024
    }

    fun buildUrl(
        prompt: String,
        aspectRatio: AspectRatioOption,
        seed: Int = abs(prompt.hashCode()) % 999_999 + 1
    ): String {
        val cleanPrompt = prompt.trim().ifBlank { "colorful 3D cartoon animation scene" }.take(900)
        val encoded = URLEncoder.encode(cleanPrompt, "UTF-8").replace("+", "%20")
        val (width, height) = dimensionsFor(aspectRatio)
        val safeSeed = abs(seed) % 999_999 + 1
        return "https://image.pollinations.ai/prompt/$encoded?width=$width&height=$height&nologo=true&safe=true&seed=$safeSeed"
    }
}

data class FreeImageResult(
    val bitmap: Bitmap,
    val modelUsed: String,
    val usedFallback: Boolean,
    val note: String
)

/**
 * Generates cartoon images completely FREE (Rp 0):
 * 1) Official Google AI Studio free tier (`gemini-2.5-flash-image` / `gemini-2.0-flash-exp-image-generation`)
 *    when the user provides a free API key.
 * 2) Zero-key fallback (`image.pollinations.ai`) when no key is configured or daily quota/429 hits.
 */
class FreeImageEngineService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun generateFreeImage(
        prompt: String,
        aspectRatio: AspectRatioOption,
        preferredEngine: FreeImageEnginePreference,
        geminiApiKey: String,
        referenceBitmap: Bitmap? = null,
        seed: Int = (System.currentTimeMillis() and 0xFFFFFF).toInt()
    ): FreeImageResult {
        val cleanedKey = geminiApiKey.trim()
        val tryGeminiFirst = preferredEngine == FreeImageEnginePreference.GEMINI_FREE && cleanedKey.isNotEmpty()

        if (tryGeminiFirst) {
            try {
                return generateWithGeminiFree(
                    apiKey = cleanedKey,
                    prompt = prompt,
                    aspectRatio = aspectRatio,
                    referenceBitmap = referenceBitmap
                )
            } catch (e: Exception) {
                Log.w(IMG_TAG, "Gemini Free Image unavailable; falling back to Pollinations Free", e)
                val fallback = generateWithPollinations(prompt, aspectRatio, seed)
                return fallback.copy(
                    usedFallback = true,
                    note = "Kuota/akses Gemini Free Image gagal (${e.message?.take(60)}). Otomatis memakai Pollinations Free (Rp 0)."
                )
            }
        }

        val pollinations = generateWithPollinations(prompt, aspectRatio, seed)
        val note = if (preferredEngine == FreeImageEnginePreference.GEMINI_FREE && cleanedKey.isEmpty()) {
            "API Key Google AI Studio belum diisi — otomatis memakai Pollinations Free (Tanpa Key, Rp 0)."
        } else {
            "Dibuat gratis dengan Pollinations Free (Rp 0)."
        }
        return pollinations.copy(
            usedFallback = preferredEngine == FreeImageEnginePreference.GEMINI_FREE,
            note = note
        )
    }

    suspend fun generateWithGeminiFree(
        apiKey: String,
        prompt: String,
        aspectRatio: AspectRatioOption,
        referenceBitmap: Bitmap? = null
    ): FreeImageResult = withContext(Dispatchers.IO) {
        val models = listOf(MODEL_GEMINI_FREE_IMAGE, MODEL_GEMINI_FREE_IMAGE_FALLBACK)
        var lastError: Exception? = null
        for (model in models) {
            try {
                val bitmap = callGeminiImageRest(apiKey, model, prompt, aspectRatio, referenceBitmap)
                return@withContext FreeImageResult(
                    bitmap = bitmap,
                    modelUsed = model,
                    usedFallback = model != MODEL_GEMINI_FREE_IMAGE,
                    note = "Dibuat gratis dengan Google AI Studio ($model)."
                )
            } catch (e: Exception) {
                lastError = e
                Log.w(IMG_TAG, "Model $model failed: ${e.message}")
            }
        }
        throw lastError ?: IOException("Gagal membuat gambar melalui Gemini Free Tier.")
    }

    private fun callGeminiImageRest(
        apiKey: String,
        model: String,
        prompt: String,
        aspectRatio: AspectRatioOption,
        referenceBitmap: Bitmap?
    ): Bitmap {
        val parts = JSONArray()
        if (referenceBitmap != null) {
            val baos = ByteArrayOutputStream()
            referenceBitmap.compress(Bitmap.CompressFormat.JPEG, 85, baos)
            val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            parts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", b64)
                    }
                )
            )
            parts.put(
                JSONObject().put(
                    "text",
                    "Keep the exact character identity, face, hair, colors, and clothing consistent with the reference image. No text or watermark. $prompt"
                )
            )
        } else {
            parts.put(JSONObject().put("text", "No text or watermark. $prompt"))
        }

        val payload = JSONObject().apply {
            put(
                "contents",
                JSONArray().put(JSONObject().put("parts", parts))
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                    put(
                        "imageConfig",
                        JSONObject().put("aspectRatio", aspectRatio.apiValue)
                    )
                }
            )
        }

        val request = Request.Builder()
            .url("$GEMINI_IMG_BASE_URL/$model:generateContent")
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                throw IOException("HTTP ${response.code}: ${detail.ifBlank { rawBody.take(150) }}")
            }
            val root = JSONObject(rawBody)
            val candidateParts = root.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IOException("Respons gambar kosong dari $model.")

            for (i in 0 until candidateParts.length()) {
                val part = candidateParts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: part.optJSONObject("inline_data")
                val dataB64 = inlineData?.optString("data").orEmpty()
                if (dataB64.isNotEmpty()) {
                    val bytes = Base64.decode(dataB64, Base64.DEFAULT)
                    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    if (bitmap != null) return bitmap
                }
            }
            throw IOException("Model $model tidak mengembalikan data gambar.")
        }
    }

    suspend fun generateWithPollinations(
        prompt: String,
        aspectRatio: AspectRatioOption,
        seed: Int = (System.currentTimeMillis() and 0xFFFFFF).toInt()
    ): FreeImageResult = withContext(Dispatchers.IO) {
        val url = PollinationsUrlBuilder.buildUrl(prompt, aspectRatio, seed)
        val request = Request.Builder()
            .url(url)
            .addHeader("User-Agent", "AnimoraAIStudio/1.0 (Android)")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Pollinations Free mengembalikan HTTP ${response.code}. Coba beberapa saat lagi.")
            }
            val bytes = response.body?.bytes()
                ?: throw IOException("Respons gambar Pollinations kosong.")
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                ?: throw IOException("Data yang diterima bukan gambar valid.")
            FreeImageResult(
                bitmap = bitmap,
                modelUsed = MODEL_POLLINATIONS_FREE,
                usedFallback = false,
                note = "Dibuat gratis dengan Pollinations Free (Rp 0)."
            )
        }
    }
}
