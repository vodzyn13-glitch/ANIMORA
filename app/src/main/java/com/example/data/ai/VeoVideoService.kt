package com.example.data.ai

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.model.AspectRatioOption
import com.example.data.model.VeoModelOption
import com.example.data.model.VideoResolutionOption
import com.example.data.model.VideoStudioMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

data class VeoStartResponse(
    val operationName: String,
    val status: String,
    val message: String
)

data class VeoPollResponse(
    val done: Boolean,
    val progressPercent: Int,
    val videoUri: String,
    val inlineVideoBytes: ByteArray?,
    val errorMessage: String
)

/**
 * Official Veo predictLongRunning REST client designed to communicate with a
 * user-configured secure HTTPS backend proxy (no API key stored in the APK).
 */
class VeoVideoService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    fun isValidHttpsUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.startsWith("https://") && trimmed.length > 12
    }

    fun buildPayloadJson(
        prompt: String,
        mode: VideoStudioMode,
        model: VeoModelOption,
        aspectRatio: AspectRatioOption,
        resolution: VideoResolutionOption,
        durationSeconds: Int,
        hasSourceImage: Boolean
    ): JSONObject {
        val instanceObj = JSONObject().apply {
            put("prompt", prompt)
            if (mode == VideoStudioMode.IMAGE_TO_VIDEO && hasSourceImage) {
                put("image", JSONObject().apply {
                    put("mimeType", "image/png")
                    put("bytesBase64Encoded", "<BASE64_IMAGE_ATTACHED_AT_SEND>")
                })
            }
        }
        return JSONObject().apply {
            put("model", model.modelId)
            put("instances", JSONArray().put(instanceObj))
            put("parameters", JSONObject().apply {
                put("sampleCount", 1)
                put("aspectRatio", aspectRatio.apiValue)
                put("resolution", resolution.apiValue)
                put("durationSeconds", durationSeconds.coerceIn(4, 8))
            })
        }
    }

    suspend fun testConnection(proxyBaseUrl: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val base = proxyBaseUrl.trim().trimEnd('/')
            if (!isValidHttpsUrl(base)) {
                return@withContext Result.failure(IllegalArgumentException("URL proxy harus menggunakan https://"))
            }
            val request = Request.Builder()
                .url("$base/health")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    Result.success("Terhubung (HTTP ${response.code})")
                } else {
                    Result.failure(IllegalStateException("Backend merespons HTTP ${response.code}. Pastikan endpoint /health tersedia."))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun startGeneration(
        proxyBaseUrl: String,
        prompt: String,
        mode: VideoStudioMode,
        model: VeoModelOption,
        aspectRatio: AspectRatioOption,
        resolution: VideoResolutionOption,
        durationSeconds: Int,
        sourceBitmap: Bitmap? = null
    ): Result<VeoStartResponse> = withContext(Dispatchers.IO) {
        try {
            val base = proxyBaseUrl.trim().trimEnd('/')
            if (!isValidHttpsUrl(base)) {
                return@withContext Result.failure(
                    IllegalStateException("Backend Veo HTTPS belum dikonfigurasi di Settings.")
                )
            }
            val instance = JSONObject().apply {
                put("prompt", prompt)
                if (mode == VideoStudioMode.IMAGE_TO_VIDEO && sourceBitmap != null) {
                    val out = ByteArrayOutputStream()
                    sourceBitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                    val encoded = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                    put("image", JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("bytesBase64Encoded", encoded)
                    })
                }
            }
            val bodyJson = JSONObject().apply {
                put("model", model.modelId)
                put("instances", JSONArray().put(instance))
                put("parameters", JSONObject().apply {
                    put("sampleCount", 1)
                    put("aspectRatio", aspectRatio.apiValue)
                    put("resolution", resolution.apiValue)
                    put("durationSeconds", durationSeconds.coerceIn(4, 8))
                })
            }

            val request = Request.Builder()
                .url("$base/veo/generate")
                .post(bodyJson.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Veo backend HTTP ${response.code}: ${raw.take(240)}")
                    )
                }
                val json = JSONObject(raw)
                val opName = json.optString("name", "")
                if (opName.isBlank()) {
                    return@withContext Result.failure(
                        IllegalStateException("Respons backend tidak memuat operation 'name'.")
                    )
                }
                Result.success(
                    VeoStartResponse(
                        operationName = opName,
                        status = "PROCESSING",
                        message = "Pekerjaan Veo diterima."
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun pollOperation(
        proxyBaseUrl: String,
        operationName: String
    ): Result<VeoPollResponse> = withContext(Dispatchers.IO) {
        try {
            val base = proxyBaseUrl.trim().trimEnd('/')
            if (!isValidHttpsUrl(base)) {
                return@withContext Result.failure(IllegalStateException("Backend Veo tidak valid."))
            }
            val queryUrl = "$base/veo/status?name=${java.net.URLEncoder.encode(operationName, "UTF-8")}"
            val request = Request.Builder().url(queryUrl).get().build()

            client.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Gagal memeriksa status (HTTP ${response.code})")
                    )
                }
                val json = JSONObject(raw)
                val done = json.optBoolean("done", false)
                val errorObj = json.optJSONObject("error")
                if (errorObj != null) {
                    return@withContext Result.success(
                        VeoPollResponse(
                            done = true,
                            progressPercent = 0,
                            videoUri = "",
                            inlineVideoBytes = null,
                            errorMessage = errorObj.optString("message", "Generasi video gagal di server.")
                        )
                    )
                }

                var videoUri = ""
                var inlineBytes: ByteArray? = null
                val responseObj = json.optJSONObject("response")
                if (responseObj != null) {
                    val samples = responseObj.optJSONArray("generatedSamples")
                        ?: responseObj.optJSONArray("videos")
                    val first = samples?.optJSONObject(0)
                    val videoObj = first?.optJSONObject("video") ?: first
                    videoUri = videoObj?.optString("uri", "")
                        ?.ifBlank { videoObj.optString("gcsUri", "") }
                        .orEmpty()
                    val b64 = videoObj?.optString("bytesBase64Encoded", "").orEmpty()
                    if (b64.isNotBlank()) {
                        inlineBytes = Base64.decode(b64, Base64.DEFAULT)
                    }
                }
                val progress = json.optInt("progressPercent", if (done) 100 else 50).coerceIn(0, 100)
                Result.success(
                    VeoPollResponse(
                        done = done,
                        progressPercent = progress,
                        videoUri = videoUri,
                        inlineVideoBytes = inlineBytes,
                        errorMessage = ""
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun downloadVideo(videoUrl: String): Result<ByteArray> = withContext(Dispatchers.IO) {
        try {
            if (!isValidHttpsUrl(videoUrl)) {
                return@withContext Result.failure(IllegalArgumentException("URI video bukan HTTPS yang valid."))
            }
            val request = Request.Builder().url(videoUrl).get().build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("Unduh video gagal HTTP ${response.code}"))
                }
                val bytes = response.body?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("Body video kosong."))
                Result.success(bytes)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
