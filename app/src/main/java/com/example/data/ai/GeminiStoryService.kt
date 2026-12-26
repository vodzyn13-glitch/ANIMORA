package com.example.data.ai

import android.util.Log
import com.example.data.model.AspectRatioOption
import com.example.data.model.CharacterSheet
import com.example.data.model.GeneratedStoryResult
import com.example.data.model.StoryLimits
import com.example.data.model.StoryScene
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "GeminiStoryService"
private const val PRIMARY_TIMEOUT_MS = 60_000L
private const val FALLBACK_TIMEOUT_MS = 75_000L

private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

object StoryErrorFormatter {
    fun format(error: Throwable, stageLabel: String = ""): String {
        val parts = mutableListOf<String>()
        if (stageLabel.isNotBlank()) {
            parts.add("[$stageLabel]")
        }
        val visited = mutableSetOf<Throwable>()
        var current: Throwable? = error
        var depth = 0
        while (current != null && depth < 5 && visited.add(current)) {
            val typeName = current.javaClass.simpleName.ifBlank { "Exception" }
            val rawMsg = (current.message ?: current.localizedMessage).orEmpty().trim()
            val prefix = if (depth == 0) "Error" else "Cause #$depth"
            when {
                current is GeminiRestApiException -> {
                    val bodyPart = current.responseBody.trim().take(360)
                    parts.add("$prefix: $typeName (HTTP ${current.httpCode}, model=${current.model})")
                    if (rawMsg.isNotBlank()) parts.add("Detail: $rawMsg")
                    if (bodyPart.isNotBlank() && !rawMsg.contains(bodyPart.take(60))) {
                        parts.add("Response: $bodyPart")
                    }
                }
                rawMsg.isNotBlank() -> {
                    parts.add("$prefix: $typeName — $rawMsg")
                }
                else -> {
                    parts.add("$prefix: $typeName (${current.toString().take(240)})")
                }
            }
            current = current.cause
            depth++
        }

        val combined = parts.joinToString("\n")
        if (combined.contains("Something unexpected happened", ignoreCase = true) && error !is GeminiRestApiException) {
            val topFrame = error.stackTrace.firstOrNull()?.let { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }.orEmpty()
            return buildString {
                append(combined)
                if (topFrame.isNotBlank()) append("\nLokasi: $topFrame")
                append("\nCatatan: SDK Firebase AI Logic mengembalikan pesan generik tanpa detail HTTP. Coba isi API Key gratis Google AI Studio (aistudio.google.com) di Settings untuk memakai endpoint REST gemini-2.5-flash langsung.")
            }
        }
        return combined.ifBlank { "${error.javaClass.simpleName}: ${error.toString().take(300)}" }
    }
}

object StoryJsonParser {
    fun parseStoryJson(rawJson: String): GeneratedStoryResult {
        val cleaned = extractJsonObject(rawJson)
        val root = JSONObject(cleaned)

        val characters = parseCharacterList(
            array = root.optJSONArray("characters"),
            category = "UTAMA",
            maxCount = StoryLimits.MAX_MAIN_CHARACTERS
        )
        val supportingCharacters = parseCharacterList(
            array = root.optJSONArray("supportingCharacters"),
            category = "PENDUKUNG",
            maxCount = StoryLimits.MAX_SUPPORTING_CHARACTERS
        )
        val scenes = parseSceneList(
            array = root.optJSONArray("scenes"),
            maxCount = StoryLimits.MAX_SCENES
        )

        return GeneratedStoryResult(
            title = root.optString("title", "Cerita Animora Baru").take(120),
            topic = root.optString("topic", "Petualangan Kartun").take(200),
            premise = root.optString("premise", "").take(1000),
            environment = root.optString("environment", "").take(2000),
            fullNarration = root.optString("fullNarration", "").take(16000),
            dialogueSummary = root.optString("dialogueSummary", "").take(12000),
            characters = characters,
            supportingCharacters = supportingCharacters,
            scenes = scenes
        )
    }

    fun parseCharacterList(
        array: JSONArray?,
        category: String,
        maxCount: Int
    ): List<CharacterSheet> {
        if (array == null) return emptyList()
        val result = mutableListOf<CharacterSheet>()
        for (i in 0 until minOf(array.length(), maxCount)) {
            val obj = array.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim().ifBlank {
                if (category == "PENDUKUNG") "Pendukung ${i + 1}" else "Karakter ${i + 1}"
            }
            val physical = obj.optString("physicalDescription", "").trim()
            val colors = obj.optString("colorPalette", "").trim()
            val clothing = obj.optString("clothing", "").trim()
            val personality = obj.optString("personality", "").trim()
            val rawVisual = obj.optString("visualPrompt", "").trim()
            val enrichedVisual = rawVisual.ifBlank {
                listOfNotNull(
                    physical.takeIf { it.isNotBlank() },
                    colors.takeIf { it.isNotBlank() }?.let { "colors: $it" },
                    clothing.takeIf { it.isNotBlank() }?.let { "wearing: $it" }
                ).joinToString(", ")
            }
            result.add(
                CharacterSheet(
                    name = name.take(120),
                    role = obj.optString("role", if (category == "PENDUKUNG") "Pendukung" else "Pemeran Utama").take(120),
                    category = category,
                    physicalDescription = physical.take(400),
                    colorPalette = colors.take(200),
                    clothing = clothing.take(300),
                    personality = personality.take(300),
                    visualPrompt = enrichedVisual.take(800),
                    voiceTone = obj.optString("voiceTone", "Ramah").take(200)
                )
            )
        }
        return result
    }

    fun parseSceneList(array: JSONArray?, maxCount: Int): List<StoryScene> {
        if (array == null) return emptyList()
        val result = mutableListOf<StoryScene>()
        for (i in 0 until minOf(array.length(), maxCount)) {
            val obj = array.optJSONObject(i) ?: continue
            val charsArray = obj.optJSONArray("charactersPresent")
            val charsPresent = mutableListOf<String>()
            if (charsArray != null) {
                for (c in 0 until minOf(charsArray.length(), 20)) {
                    val cname = charsArray.optString(c, "").trim()
                    if (cname.isNotBlank() && cname !in charsPresent) {
                        charsPresent.add(cname.take(120))
                    }
                }
            }
            result.add(
                StoryScene(
                    sceneNumber = (i + 1).toLong(),
                    title = obj.optString("title", "Adegan ${i + 1}").take(120),
                    description = obj.optString("description", "").take(600),
                    charactersPresent = charsPresent,
                    narration = obj.optString("narration", "").take(1400),
                    dialogue = obj.optString("dialogue", "").take(1400),
                    imagePrompt = obj.optString("imagePrompt", "").take(1400),
                    videoPrompt = obj.optString("videoPrompt", "").take(1400),
                    durationSeconds = obj.optLong("durationSeconds", 8L).coerceIn(4L, 16L)
                )
            )
        }
        return result
    }

    fun normalizeStoryCounts(
        base: GeneratedStoryResult,
        targetScenes: Int,
        targetMainChars: Int,
        targetSupportingChars: Int
    ): GeneratedStoryResult {
        val mainTrimmed = base.characters.take(targetMainChars)
        val supportTrimmed = base.supportingCharacters.take(targetSupportingChars)
        val allCharacters = mainTrimmed + supportTrimmed
        val scenesTrimmed = base.scenes.take(targetScenes).mapIndexed { idx, scene ->
            val mergedPrompt = mergeCharacterVisualLock(
                baseImagePrompt = scene.imagePrompt,
                charactersPresent = scene.charactersPresent,
                allCharacters = allCharacters
            )
            scene.copy(
                sceneNumber = (idx + 1).toLong(),
                imagePrompt = mergedPrompt.take(1400)
            )
        }
        return base.copy(
            characters = mainTrimmed,
            supportingCharacters = supportTrimmed,
            scenes = scenesTrimmed
        )
    }

    fun mergeCharacterVisualLock(
        baseImagePrompt: String,
        charactersPresent: List<String>,
        allCharacters: List<CharacterSheet>
    ): String {
        val matching = if (charactersPresent.isNotEmpty()) {
            allCharacters.filter { ch ->
                charactersPresent.any { it.equals(ch.name, ignoreCase = true) }
            }
        } else {
            emptyList()
        }
        val missingLocks = matching.mapNotNull { ch ->
            val lock = ch.visualPrompt.ifBlank { ch.toConsistencyLockLine() }.trim()
            if (lock.isBlank()) null
            else {
                val alreadyIncluded = baseImagePrompt.contains(ch.name, ignoreCase = true) &&
                    baseImagePrompt.contains(lock.take(24), ignoreCase = true)
                if (alreadyIncluded) null else "${ch.name}: $lock"
            }
        }
        return if (missingLocks.isEmpty()) {
            baseImagePrompt
        } else {
            val base = baseImagePrompt.trim().ifBlank { "Cinematic 3D cartoon storytelling scene" }
            "$base. Character visual lock (keep identical face, outfit, colors): ${missingLocks.joinToString("; ")}"
        }
    }

    fun buildCharacterConsistencyBlock(
        mainChars: List<CharacterSheet>,
        supportingChars: List<CharacterSheet>
    ): String = buildString {
        if (mainChars.isNotEmpty()) {
            appendLine("KARAKTER UTAMA (KUNCI DESAIN — JANGAN UBAH WARNA/PAKAIAN/BENTUK):")
            mainChars.forEach { appendLine("- ${it.toConsistencyLockLine()}") }
        }
        if (supportingChars.isNotEmpty()) {
            appendLine("KARAKTER PENDUKUNG (KUNCI DESAIN — JANGAN UBAH WARNA/PAKAIAN/BENTUK):")
            supportingChars.forEach { appendLine("- ${it.toConsistencyLockLine()}") }
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) return trimmed.substring(start, end + 1)
        return trimmed
    }
}

class GeminiStoryService {
    private val characterItemSchema = Schema.obj(
        properties = mapOf(
            "name" to Schema.string(description = "Nama karakter unik"),
            "role" to Schema.string(description = "Peran dan fungsi spesifik karakter dalam cerita"),
            "physicalDescription" to Schema.string(description = "Deskripsi fisik detail (usia, tinggi, bentuk wajah, rambut, ciri khas) dalam Bahasa Indonesia"),
            "colorPalette" to Schema.string(description = "Palet warna utama karakter (misal: jaket biru tua, rambut hitam, syal emas)"),
            "clothing" to Schema.string(description = "Detail pakaian & aksesori tetap karakter dalam Bahasa Indonesia"),
            "personality" to Schema.string(description = "Kepribadian dan sifat utama karakter dalam Bahasa Indonesia"),
            "visualPrompt" to Schema.string(description = "Deskripsi visual konsisten dalam Bahasa Inggris (physical traits, exact colors, outfit) untuk generator gambar"),
            "voiceTone" to Schema.string(description = "Karakter suara dalam Bahasa Indonesia")
        )
    )

    private val sceneItemSchema = Schema.obj(
        properties = mapOf(
            "sceneNumber" to Schema.integer(description = "Nomor urut adegan"),
            "title" to Schema.string(description = "Judul singkat adegan"),
            "description" to Schema.string(description = "Deskripsi aksi & suasana adegan dalam Bahasa Indonesia"),
            "charactersPresent" to Schema.array(
                items = Schema.string(description = "Nama karakter yang benar-benar relevan muncul di adegan ini"),
                description = "Daftar nama karakter yang muncul pada adegan ini saja"
            ),
            "narration" to Schema.string(description = "Narasi adegan berbahasa Indonesia yang mengalir tanpa pengulangan"),
            "dialogue" to Schema.string(description = "Dialog adegan berbahasa Indonesia antar karakter yang hadir"),
            "imagePrompt" to Schema.string(description = "Prompt visual detail berbahasa Inggris dengan ciri fisik, warna & pakaian karakter yang terkunci konsisten"),
            "videoPrompt" to Schema.string(description = "Prompt gerakan kamera dan aksi berbahasa Inggris untuk Veo"),
            "durationSeconds" to Schema.integer(description = "Durasi klip dalam detik (4, 6, atau 8)")
        )
    )

    private val storySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Judul cerita kartun yang menarik dalam Bahasa Indonesia"),
            "topic" to Schema.string(description = "Topik utama atau genre cerita"),
            "premise" to Schema.string(description = "Ringkasan premis 1-2 kalimat dalam Bahasa Indonesia"),
            "environment" to Schema.string(description = "Deskripsi dunia dan lingkungan visual cerita"),
            "fullNarration" to Schema.string(description = "Narasi storytelling lengkap berbahasa Indonesia sesuai jumlah adegan"),
            "dialogueSummary" to Schema.string(description = "Kumpulan dialog kunci antar karakter dalam Bahasa Indonesia"),
            "characters" to Schema.array(
                items = characterItemSchema,
                description = "Daftar karakter UTAMA tepat sebanyak jumlah yang diminta (1-10)"
            ),
            "supportingCharacters" to Schema.array(
                items = characterItemSchema,
                description = "Daftar karakter PENDUKUNG tepat sebanyak jumlah yang diminta (0-10)"
            ),
            "scenes" to Schema.array(
                items = sceneItemSchema,
                description = "Daftar adegan storyboard berurutan tepat sebanyak jumlah yang diminta (1-10)"
            )
        )
    )

    private val supplementCharactersSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = characterItemSchema,
                description = "Daftar karakter tambahan yang belum dibuat"
            )
        )
    )

    private val supplementScenesSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = sceneItemSchema,
                description = "Daftar adegan lanjutan baru tanpa mengulang adegan sebelumnya"
            )
        )
    )

    private val systemText = """
        Kamu adalah sutradara dan penulis naskah storytelling kartun profesional untuk Animora AI Studio.
        Selalu hasilkan judul, topik, premis, lingkungan, narasi, dialog, deskripsi fisik, palet warna, pakaian, dan kepribadian dalam Bahasa Indonesia yang alami, imajinatif, dan emosional.
        Untuk kolom visualPrompt, imagePrompt, dan videoPrompt, tulis dalam Bahasa Inggris yang deskriptif, sinematik, dan KONSISTEN antar adegan.
        Aturan WAJIB:
        1. Patuhi secara eksak jumlah karakter utama, jumlah karakter pendukung, dan jumlah adegan yang diminta pengguna.
        2. Pisahkan karakter utama (characters) dan karakter pendukung (supportingCharacters). Setiap karakter wajib punya fungsi nyata dalam cerita.
        3. Kunci desain setiap karakter: JANGAN pernah mengganti warna, pakaian, bentuk fisik, atau ciri khas karakter di adegan mana pun.
        4. Di setiap adegan, kolom charactersPresent hanya berisi karakter yang relevan dengan cerita di adegan tersebut.
        5. Sesuaikan panjang dan alur cerita dengan jumlah adegan (awal, konflik, perkembangan, klimaks, resolusi) tanpa pengulangan yang tidak perlu.
        6. Hindari teks atau watermark pada prompt visual.
    """.trimIndent()

    private fun buildConfig(level: ThinkingLevel, schema: Schema = storySchema) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 16384
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, storySchema),
            systemInstruction = content { text(systemText) }
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, storySchema),
            systemInstruction = content { text(systemText) }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            // Fail over to secondary model on transient errors OR opaque generic server errors
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg } ||
                "something unexpected happened" in msg
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        var primaryError: Throwable? = null
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            primaryError = e
            Log.w(TAG, "Primary story model timed out; failing over to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            primaryError = e
            Log.w(TAG, "Primary story model transient error; failing over to gemini-3.5-flash-lite", e)
        }
        return try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
        } catch (e: CancellationException) {
            throw e
        } catch (fallbackError: Exception) {
            val primaryDetail = primaryError?.let { StoryErrorFormatter.format(it, "gemini-4-hydrogen") }.orEmpty()
            val fallbackDetail = StoryErrorFormatter.format(fallbackError, "gemini-3.5-flash-lite")
            throw IllegalStateException("$primaryDetail\n\n$fallbackDetail", fallbackError)
        }
    }

    private suspend fun generateStreamText(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        promptText: String,
        onStreamProgress: (Int) -> Unit = {}
    ): String = runWithFallback(primary, fallback) { model ->
        val buffer = StringBuilder()
        model.generateContentStream(promptText).collect { chunk ->
            val delta = chunk.text
            if (!delta.isNullOrEmpty()) {
                buffer.append(delta)
                onStreamProgress(buffer.length)
            }
        }
        buffer.toString()
    }

    private val restStoryService = GeminiRestStoryService()

    suspend fun generateStory(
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
        byoApiKey: String = "",
        onStreamProgress: (Int) -> Unit = {}
    ): GeneratedStoryResult {
        val targetDuration = when (preferredSceneDurationSeconds) {
            4, 6, 8 -> preferredSceneDurationSeconds
            else -> 6
        }
        val cleanCustomName = customCharacterName.trim()
        val cleanCustomDesc = customCharacterDescription.trim()

        var byoRestError: Exception? = null
        if (byoApiKey.isNotBlank()) {
            try {
                return restStoryService.generateStory(
                    apiKey = byoApiKey,
                    userInstruction = userInstruction,
                    autoPickTopic = autoPickTopic,
                    visualStyle = visualStyle,
                    aspectRatio = aspectRatio,
                    sceneCount = sceneCount,
                    characterCount = characterCount,
                    supportingCharacterCount = supportingCharacterCount,
                    preferredSceneDurationSeconds = targetDuration,
                    customCharacterName = cleanCustomName,
                    customCharacterDescription = cleanCustomDesc,
                    onStreamProgress = onStreamProgress
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Immediately surface non-transient REST errors (e.g. invalid API key 400/401/403/404)
                if (e is GeminiRestApiException && e.httpCode in setOf(400, 401, 403, 404)) {
                    throw e
                }
                byoRestError = e
                Log.w(TAG, "BYO Gemini REST story call failed; trying built-in free engine", e)
            }
        }

        val clampedScenes = sceneCount.coerceIn(StoryLimits.MIN_SCENES, StoryLimits.MAX_SCENES)
        val clampedMainChars = characterCount.coerceIn(StoryLimits.MIN_MAIN_CHARACTERS, StoryLimits.MAX_MAIN_CHARACTERS)
        val clampedSupportChars = supportingCharacterCount.coerceIn(
            StoryLimits.MIN_SUPPORTING_CHARACTERS,
            StoryLimits.MAX_SUPPORTING_CHARACTERS
        )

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
            appendLine("- Durasi tiap adegan (durationSeconds): $targetDuration detik.")
            if (cleanCustomName.isNotBlank() || cleanCustomDesc.isNotBlank()) {
                appendLine("KARAKTER UTAMA KUSTOM (WAJIB DIPERTAHANKAN SAMA PERSIS):")
                if (cleanCustomName.isNotBlank()) appendLine("- Nama karakter utama pertama: \"$cleanCustomName\"")
                if (cleanCustomDesc.isNotBlank()) appendLine("- Deskripsi singkat / ciri fisik / kostum: \"$cleanCustomDesc\"")
                appendLine("Gunakan karakter ini sebagai pemeran utama pertama dan kunci desain visualnya di semua adegan (cocok untuk cerita bersambung/Part 2).")
            }
            appendLine("Pastikan setiap karakter punya name, role, physicalDescription, colorPalette, clothing, personality, visualPrompt, dan voiceTone.")
            appendLine("Pastikan setiap adegan punya sceneNumber, title, description, charactersPresent, narration, dialogue, imagePrompt (dengan ciri fisik, warna & pakaian karakter terkunci konsisten), videoPrompt, dan durationSeconds ($targetDuration).")
        }

        val jsonText = try {
            generateStreamText(primaryModel, fallbackModel, promptText, onStreamProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (fallbackErr: Exception) {
            if (byoRestError != null) {
                val restDetail = StoryErrorFormatter.format(byoRestError, "Gemini REST BYO Key")
                val builtinDetail = StoryErrorFormatter.format(fallbackErr, "Built-in Free Engine")
                throw IllegalStateException("$restDetail\n\n$builtinDetail", fallbackErr)
            }
            throw fallbackErr
        }
        if (jsonText.isBlank()) {
            throw IllegalStateException("Gemini mengembalikan respons cerita kosong.")
        }

        var result = StoryJsonParser.parseStoryJson(jsonText)

        // Completion pass 1: ensure exact main character count
        if (result.characters.size < clampedMainChars) {
            val missing = clampedMainChars - result.characters.size
            val existingNames = (result.characters + result.supportingCharacters).joinToString(", ") { it.name }
            val extras = generateMissingCharacters(
                storyTitle = result.title,
                premise = result.premise,
                category = "UTAMA",
                missingCount = missing,
                existingNames = existingNames,
                visualStyle = visualStyle
            )
            result = result.copy(characters = result.characters + extras)
        }

        // Completion pass 2: ensure exact supporting character count
        if (result.supportingCharacters.size < clampedSupportChars) {
            val missing = clampedSupportChars - result.supportingCharacters.size
            val existingNames = (result.characters + result.supportingCharacters).joinToString(", ") { it.name }
            val extras = generateMissingCharacters(
                storyTitle = result.title,
                premise = result.premise,
                category = "PENDUKUNG",
                missingCount = missing,
                existingNames = existingNames,
                visualStyle = visualStyle
            )
            result = result.copy(supportingCharacters = result.supportingCharacters + extras)
        }

        // Completion pass 3: ensure exact scene count with character consistency lock
        if (result.scenes.size < clampedScenes) {
            val missing = clampedScenes - result.scenes.size
            val extraScenes = generateMissingScenes(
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
        val consistencyBlock = StoryJsonParser.buildCharacterConsistencyBlock(
            normalized.characters,
            normalized.supportingCharacters
        )
        Log.d(
            TAG,
            "Story generated: scenes=${finalScenes.size}/$clampedScenes (${targetDuration}s), main=${normalized.characters.size}/$clampedMainChars, support=${normalized.supportingCharacters.size}/$clampedSupportChars, lockLen=${consistencyBlock.length}"
        )
        return normalized.copy(scenes = finalScenes)
    }

    private suspend fun generateMissingCharacters(
        storyTitle: String,
        premise: String,
        category: String,
        missingCount: Int,
        existingNames: String,
        visualStyle: String
    ): List<CharacterSheet> {
        val primary = Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, supplementCharactersSchema),
            systemInstruction = content { text(systemText) }
        )
        val fallback = Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, supplementCharactersSchema),
            systemInstruction = content { text(systemText) }
        )
        val prompt = """
            Untuk cerita "$storyTitle" ($premise), gaya visual "$visualStyle":
            Karakter yang sudah ada: $existingNames.
            Buat TEPAT $missingCount karakter $category BARU yang berbeda nama, berbeda warna, dan punya fungsi nyata dalam cerita.
        """.trimIndent()
        return runCatching {
            val raw = generateStreamText(primary, fallback, prompt)
            val obj = JSONObject(raw.trim().let { s ->
                val a = s.indexOf('{'); val b = s.lastIndexOf('}')
                if (a >= 0 && b > a) s.substring(a, b + 1) else s
            })
            StoryJsonParser.parseCharacterList(obj.optJSONArray("items"), category, missingCount)
        }.getOrDefault(emptyList())
    }

    private suspend fun generateMissingScenes(
        result: GeneratedStoryResult,
        targetScenes: Int,
        missingCount: Int,
        visualStyle: String
    ): List<StoryScene> {
        val primary = Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW, supplementScenesSchema),
            systemInstruction = content { text(systemText) }
        )
        val fallback = Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL, supplementScenesSchema),
            systemInstruction = content { text(systemText) }
        )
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

            Buat TEPAT $missingCount adegan BARU mulai dari adegan $startNum hingga $targetScenes tanpa mengulang adegan sebelumnya.
            Pastikan setiap adegan memiliki title, description, charactersPresent (hanya yang relevan), narration, dialogue, imagePrompt (dengan ciri fisik, warna & pakaian karakter yang sama persis), videoPrompt, dan durationSeconds.
        """.trimIndent()
        return runCatching {
            val raw = generateStreamText(primary, fallback, prompt)
            val obj = JSONObject(raw.trim().let { s ->
                val a = s.indexOf('{'); val b = s.lastIndexOf('}')
                if (a >= 0 && b > a) s.substring(a, b + 1) else s
            })
            StoryJsonParser.parseSceneList(obj.optJSONArray("items"), missingCount)
        }.getOrDefault(emptyList())
    }
}
