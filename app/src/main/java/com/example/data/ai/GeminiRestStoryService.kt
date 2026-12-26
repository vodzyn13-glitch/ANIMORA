package com.example.data.ai

import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.CharacterSheet
import com.example.data.model.GeneratedStoryResult
import com.example.data.model.StoryLimits
import com.example.data.model.StoryScene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val REST_TAG = "GeminiRestStoryService"
private const val GEMINI_BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"
private const val PRIMARY_FREE_STORY_MODEL = "gemini-3.5-flash-lite"
private const val FALLBACK_FREE_STORY_MODEL = "gemini-3.5-flash-lite"

class GeminiRestApiException(
    val model: String,
    val httpCode: Int,
    val responseBody: String,
    message: String,
    cause: Throwable? = null
) : IOException(message, cause)

/**
 * Calls the official Gemini Developer REST API using the user's own free-tier
 * Google AI Studio API key (`x-goog-api-key` header, never in URL query).
 */
class GeminiRestStoryService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(75, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val systemText = """
        Kamu adalah sutradara dan penulis naskah storytelling kartun profesional untuk Animora AI Studio.
        Selalu hasilkan judul, topik, premis, lingkungan, narasi, dialog, deskripsi fisik, palet warna, pakaian, dan kepribadian dalam Bahasa Indonesia yang alami, imajinatif, dan emosional.
        Untuk kolom visualPrompt, imagePrompt, dan videoPrompt, tulis dalam Bahasa Inggris yang deskriptif, sinematik, dan KONSISTEN antar adegan.
        Keluaran WAJIB berupa JSON valid dengan skema:
        {
          "title": "string",
          "topic": "string",
          "premise": "string",
          "environment": "string",
          "fullNarration": "string",
          "dialogueSummary": "string",
          "characters": [
            {
              "name": "string",
              "role": "string",
              "physicalDescription": "string",
              "colorPalette": "string",
              "clothing": "string",
              "personality": "string",
              "visualPrompt": "English visual lock description",
              "voiceTone": "string"
            }
          ],
          "supportingCharacters": [ { same fields as characters } ],
          "scenes": [
            {
              "sceneNumber": 1,
              "title": "string",
              "description": "string",
              "charactersPresent": ["string"],
              "narration": "string",
              "dialogue": "string",
              "imagePrompt": "English cinematic cartoon image prompt with locked character colors/outfit/features",
              "videoPrompt": "English camera motion and action prompt (e.g. slow zoom in, pan left, pan right)",
              "durationSeconds": 6
            }
          ]
        }
        Aturan WAJIB:
        1. Patuhi secara eksak jumlah karakter utama, jumlah karakter pendukung, dan jumlah adegan yang diminta pengguna.
        2. Pisahkan karakter utama (characters) dan karakter pendukung (supportingCharacters). Setiap karakter wajib punya fungsi nyata dalam cerita.
        3. Kunci desain setiap karakter: JANGAN pernah mengganti warna, pakaian, bentuk fisik, atau ciri khas karakter di adegan mana pun.
        4. Di setiap adegan, kolom charactersPresent hanya berisi karakter yang relevan dengan adegan tersebut.
        5. Hindari teks atau watermark pada prompt visual.
    """.trimIndent()

    suspend fun testConnection(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("API Key kosong."))
        }
        try {
            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(JSONObject().put("text", "Balas satu kata saja: OK"))
                        )
                    )
                )
                put(
                    "generationConfig",
                    JSONObject().put("maxOutputTokens", 16)
                )
            }
            val responseText = executeGenerateContent(
                apiKey = cleanedKey,
                model = PRIMARY_FREE_STORY_MODEL,
                bodyJson = bodyJson
            )
            Result.success("Terhubung ke $PRIMARY_FREE_STORY_MODEL (${responseText.trim().take(20)})")
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun generateStory(
        apiKey: String,
        userInstruction: String,
        autoPickTopic: Boolean,
        visualStyle: String,
        aspectRatio: AspectRatioOption,
        sceneCount: Int,
        characterCount: Int,
        supportingCharacterCount: Int = 0,
        preferredSceneDurationSeconds: Int = 6,
        customCharacterName: String = "",
        customCharacterDescription: String = "",
        onStreamProgress: (Int) -> Unit = {}
    ): GeneratedStoryResult = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        require(cleanedKey.isNotEmpty()) { "API Key Google AI Studio belum diisi." }

        val clampedScenes = sceneCount.coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES)
        val clampedMainChars = characterCount.coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS)
        val clampedSupportChars = supportingCharacterCount.coerceIn(
            StoryLimits.MIN_SUPPORTING_CHARACTERS,
            StoryLimits.MAX_SUPPORTING_CHARACTERS
        )
        val targetDuration = when (preferredSceneDurationSeconds) {
            4, 6, 8 -> preferredSceneDurationSeconds
            else -> 6
        }
        val cleanCustomName = customCharacterName.trim()
        val cleanCustomDesc = customCharacterDescription.trim()

        val promptText = buildString {
            if (autoPickTopic || userInstruction.isBlank()) {
                appendLine("Pilih secara otomatis satu topik cerita kartun storytelling yang segar, unik, hangat, dan cocok untuk penonton Indonesia.")
            } else {
                appendLine("Gunakan instruksi pengguna berikut sebagai inti cerita: \"$userInstruction\"")
            }
            appendLine("Gaya visual utama: $visualStyle")
            appendLine("Rasio layar target: ${aspectRatio.apiValue}")
            appendLine("TARGET EKSAK (WAJIB DIPENUHI):")
            appendLine("- Jumlah karakter UTAMA (characters): TEPAT $clampedMainChars karakter.")
            appendLine("- Jumlah karakter PENDUKUNG (supportingCharacters): TEPAT $clampedSupportChars karakter.")
            appendLine("- Jumlah adegan storyboard (scenes): TEPAT $clampedScenes adegan.")
            appendLine("- Durasi default tiap adegan (durationSeconds): $targetDuration detik.")
            if (cleanCustomName.isNotBlank() || cleanCustomDesc.isNotBlank()) {
                appendLine("KARAKTER UTAMA KUSTOM (WAJIB DIPERTAHANKAN SAMA PERSIS):")
                if (cleanCustomName.isNotBlank()) appendLine("- Nama karakter utama pertama: \"$cleanCustomName\"")
                if (cleanCustomDesc.isNotBlank()) appendLine("- Deskripsi singkat / ciri fisik / kostum: \"$cleanCustomDesc\"")
                appendLine("Gunakan karakter ini sebagai pemeran utama pertama dan kunci desain visualnya di semua adegan (cocok untuk cerita bersambung/Part 2).")
            }
            appendLine("Balas HANYA objek JSON valid tanpa markdown.")
        }

        val rawJson = callWithModelFallback(cleanedKey, promptText)
        onStreamProgress(rawJson.length)
        var result = StoryJsonParser.parseStoryJson(rawJson)

        if (result.characters.size < clampedMainChars) {
            val missing = clampedMainChars - result.characters.size
            val existingNames = (result.characters + result.supportingCharacters).joinToString(", ") { it.name }
            val extras = generateMissingCharacters(
                apiKey = cleanedKey,
                storyTitle = result.title,
                premise = result.premise,
                category = "UTAMA",
                missingCount = missing,
                existingNames = existingNames,
                visualStyle = visualStyle
            )
            result = result.copy(characters = result.characters + extras)
        }

        if (result.supportingCharacters.size < clampedSupportChars) {
            val missing = clampedSupportChars - result.supportingCharacters.size
            val existingNames = (result.characters + result.supportingCharacters).joinToString(", ") { it.name }
            val extras = generateMissingCharacters(
                apiKey = cleanedKey,
                storyTitle = result.title,
                premise = result.premise,
                category = "PENDUKUNG",
                missingCount = missing,
                existingNames = existingNames,
                visualStyle = visualStyle
            )
            result = result.copy(supportingCharacters = result.supportingCharacters + extras)
        }

        if (result.scenes.size < clampedScenes) {
            val missing = clampedScenes - result.scenes.size
            val extraScenes = generateMissingScenes(
                apiKey = cleanedKey,
                result = result,
                targetScenes = clampedScenes,
                missingCount = missing,
                visualStyle = visualStyle
            )
            result = result.copy(scenes = result.scenes + extraScenes)
        }

        val normalized = StoryJsonParser.normalizeStoryCounts(
            base = result,
            targetScenes = clampedScenes,
            targetMainChars = clampedMainChars,
            targetSupportingChars = clampedSupportChars
        )
        val finalScenes = normalized.scenes.map { it.copy(durationSeconds = targetDuration.toLong()) }
        Log.d(
            REST_TAG,
            "BYO story generated: scenes=${finalScenes.size}/$clampedScenes (${targetDuration}s), main=${normalized.characters.size}/$clampedMainChars, support=${normalized.supportingCharacters.size}/$clampedSupportChars"
        )
        normalized.copy(scenes = finalScenes)
    }

    private fun generateMissingCharacters(
        apiKey: String,
        storyTitle: String,
        premise: String,
        category: String,
        missingCount: Int,
        existingNames: String,
        visualStyle: String
    ): List<CharacterSheet> {
        val prompt = """
            Untuk cerita "$storyTitle" ($premise), gaya visual "$visualStyle":
            Karakter yang sudah ada: $existingNames.
            Buat TEPAT $missingCount karakter $category BARU yang berbeda nama, warna, pakaian, dan fungsi cerita.
            Kembalikan HANYA JSON: {"items": [ { "name": "", "role": "", "physicalDescription": "", "colorPalette": "", "clothing": "", "personality": "", "visualPrompt": "", "voiceTone": "" } ]}
        """.trimIndent()
        return runCatching {
            val raw = callWithModelFallback(apiKey, prompt)
            val obj = extractJsonObj(raw)
            StoryJsonParser.parseCharacterList(obj.optJSONArray("items"), category, missingCount)
        }.getOrDefault(emptyList())
    }

    private fun generateMissingScenes(
        apiKey: String,
        result: GeneratedStoryResult,
        targetScenes: Int,
        missingCount: Int,
        visualStyle: String
    ): List<StoryScene> {
        val startNum = result.scenes.size + 1
        val previousSummary = result.scenes.joinToString("\n") {
            "Adegan ${it.sceneNumber}: ${it.title} — ${it.description.ifBlank { it.narration.take(120) }}"
        }
        val lock = StoryJsonParser.buildCharacterConsistencyBlock(
            result.characters,
            result.supportingCharacters
        )
        val prompt = """
            Lanjutkan storyboard cerita "${result.title}" (gaya visual "$visualStyle").
            Total adegan target: $targetScenes. Adegan yang sudah ada:
            $previousSummary

            $lock

            Buat TEPAT $missingCount adegan BARU mulai dari adegan $startNum hingga $targetScenes tanpa mengulang.
            Kembalikan HANYA JSON: {"items": [ { "sceneNumber": $startNum, "title": "", "description": "", "charactersPresent": [], "narration": "", "dialogue": "", "imagePrompt": "", "videoPrompt": "", "durationSeconds": 6 } ]}
        """.trimIndent()
        return runCatching {
            val raw = callWithModelFallback(apiKey, prompt)
            val obj = extractJsonObj(raw)
            StoryJsonParser.parseSceneList(obj.optJSONArray("items"), missingCount)
        }.getOrDefault(emptyList())
    }

    private fun callWithModelFallback(apiKey: String, promptText: String): String {
        val payload = JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemText))
                )
            )
            put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", promptText))
                    )
                )
            )
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseMimeType", "application/json")
                    put("maxOutputTokens", 16384)
                }
            )
        }
        return try {
            executeGenerateContent(apiKey, PRIMARY_FREE_STORY_MODEL, payload)
        } catch (primaryError: Exception) {
            if (!shouldFallback(primaryError)) throw primaryError
            Log.w(REST_TAG, "Primary REST model failed; falling back to $FALLBACK_FREE_STORY_MODEL", primaryError)
            try {
                executeGenerateContent(apiKey, FALLBACK_FREE_STORY_MODEL, payload)
            } catch (fallbackError: Exception) {
                val combined = "Primary ($PRIMARY_FREE_STORY_MODEL): ${primaryError.message}\nFallback ($FALLBACK_FREE_STORY_MODEL): ${fallbackError.message}"
                if (fallbackError is GeminiRestApiException) {
                    throw GeminiRestApiException(
                        model = fallbackError.model,
                        httpCode = fallbackError.httpCode,
                        responseBody = fallbackError.responseBody,
                        message = combined,
                        cause = fallbackError
                    )
                }
                throw IOException(combined, fallbackError)
            }
        }
    }

    private fun shouldFallback(e: Exception): Boolean {
        val msg = e.message.orEmpty().lowercase()
        return msg.contains("429") ||
            msg.contains("503") ||
            msg.contains("504") ||
            msg.contains("quota") ||
            msg.contains("resource_exhausted") ||
            msg.contains("overloaded") ||
            msg.contains("timeout")
    }

    private fun executeGenerateContent(
        apiKey: String,
        model: String,
        bodyJson: JSONObject
    ): String {
        val url = "$GEMINI_BASE_URL/$model:generateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMediaType))
            .build()

        client.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                val detail = runCatching {
                    JSONObject(rawBody).optJSONObject("error")?.optString("message")
                }.getOrNull().orEmpty()
                val snippet = detail.ifBlank { rawBody.take(400) }.ifBlank { response.message.ifBlank { "No response body" } }
                throw GeminiRestApiException(
                    model = model,
                    httpCode = response.code,
                    responseBody = rawBody.take(500),
                    message = "HTTP ${response.code} ($model): $snippet"
                )
            }
            val root = JSONObject(rawBody)
            val candidates = root.optJSONArray("candidates")
                ?: throw GeminiRestApiException(
                    model = model,
                    httpCode = response.code,
                    responseBody = rawBody.take(500),
                    message = "HTTP ${response.code} ($model): Respons Gemini tidak memuat candidates. Body: ${rawBody.take(280)}"
                )
            val parts = candidates.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw GeminiRestApiException(
                    model = model,
                    httpCode = response.code,
                    responseBody = rawBody.take(500),
                    message = "HTTP ${response.code} ($model): Respons Gemini kosong. Body: ${rawBody.take(280)}"
                )
            val sb = StringBuilder()
            for (i in 0 until parts.length()) {
                val text = parts.optJSONObject(i)?.optString("text").orEmpty()
                if (text.isNotEmpty()) sb.append(text)
            }
            return sb.toString()
        }
    }

    private fun extractJsonObj(raw: String): JSONObject {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        val sliced = if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        return JSONObject(sliced)
    }
}
