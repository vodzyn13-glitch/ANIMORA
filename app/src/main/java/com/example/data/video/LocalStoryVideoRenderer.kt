package com.example.data.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.Log
import com.example.data.model.AspectRatioOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.min

private const val RENDER_TAG = "LocalStoryVideoRenderer"
const val MODEL_LOCAL_MEDIACODEC_FREE = "local-mediacodec-free"

data class RenderSceneClip(
    val bitmap: Bitmap,
    val title: String,
    val narration: String,
    val dialogue: String,
    val motionPrompt: String,
    val durationSeconds: Int
)

enum class KenBurnsMotion {
    ZOOM_IN,
    ZOOM_OUT,
    PAN_LEFT,
    PAN_RIGHT
}

object VideoRenderPlanner {
    fun outputDimensions(aspectRatio: AspectRatioOption): Pair<Int, Int> = when (aspectRatio) {
        AspectRatioOption.RATIO_9_16 -> 720 to 1280
        AspectRatioOption.RATIO_16_9 -> 1280 to 720
        AspectRatioOption.RATIO_1_1 -> 720 to 720
    }

    fun pickMotion(motionPrompt: String, clipIndex: Int): KenBurnsMotion {
        val lower = motionPrompt.lowercase(Locale.ROOT)
        return when {
            "pan left" in lower || "geser kiri" in lower -> KenBurnsMotion.PAN_LEFT
            "pan right" in lower || "geser kanan" in lower -> KenBurnsMotion.PAN_RIGHT
            "zoom out" in lower || "pull back" in lower -> KenBurnsMotion.ZOOM_OUT
            "zoom in" in lower || "push in" in lower -> KenBurnsMotion.ZOOM_IN
            else -> KenBurnsMotion.entries[clipIndex % KenBurnsMotion.entries.size]
        }
    }

    val ALLOWED_SCENE_DURATIONS_SEC = listOf(4, 6, 8)

    fun normalizeSceneDuration(seconds: Int): Int = when {
        seconds <= 4 -> 4
        seconds >= 8 -> 8
        else -> 6
    }

    fun estimateTotalDurationSeconds(sceneCount: Int, perSceneSeconds: Int): Int =
        sceneCount.coerceAtLeast(1) * normalizeSceneDuration(perSceneSeconds)
}

private data class PcmAudioChunk(
    val samples: ShortArray,
    val sampleRate: Int,
    val channels: Int
)

/**
 * Pure offline on-device storytelling video renderer using Android MediaCodec (H.264/AVC),
 * MediaMuxer (MP4), Canvas Ken Burns motion + Indonesian subtitle pill overlays, and
 * optional Android TextToSpeech (Bahasa Indonesia) narration muxed as AAC audio.
 *
 * Costs Rp 0 and requires no billing or remote GPU server.
 */
class LocalStoryVideoRenderer {

    suspend fun renderStoryMp4(
        context: Context,
        clips: List<RenderSceneClip>,
        aspectRatio: AspectRatioOption,
        outputFile: File,
        enableTts: Boolean = true,
        enableSubtitles: Boolean = true,
        onProgress: (String, Float) -> Unit = { _, _ -> }
    ): Result<File> = withContext(Dispatchers.IO) {
        if (clips.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Tidak ada adegan gambar untuk dirender."))
        }

        outputFile.parentFile?.mkdirs()
        if (outputFile.exists()) outputFile.delete()

        val tempWavFiles = mutableListOf<File>()
        try {
            val (width, height) = VideoRenderPlanner.outputDimensions(aspectRatio)
            val fps = 20

            // Step 1: Optionally synthesize Indonesian narration with Android TTS
            val clipAudioChunks: List<PcmAudioChunk?> = if (enableTts) {
                onProgress("Menyiapkan narasi suara (TTS Indonesia)...", 0.05f)
                synthesizeClipsWithTts(context, clips, tempWavFiles, onProgress)
            } else {
                List(clips.size) { null }
            }

            // Compute exact durations (use TTS audio length if longer than scene default, capped safely)
            val clipDurationsSec = clips.mapIndexed { idx, clip ->
                val baseSec = clip.durationSeconds.coerceIn(4, 12).toFloat()
                val audio = clipAudioChunks.getOrNull(idx)
                if (audio != null && audio.sampleRate > 0 && audio.channels > 0) {
                    val audioSec = audio.samples.size.toFloat() / (audio.sampleRate * audio.channels)
                    max(baseSec, audioSec + 0.5f).coerceAtMost(20f)
                } else {
                    baseSec
                }
            }

            val totalDurationSec = clipDurationsSec.sum().coerceAtLeast(1f)
            val targetSampleRate = clipAudioChunks.firstOrNull { it != null }?.sampleRate ?: 22050
            val mergedPcm = if (clipAudioChunks.any { it != null }) {
                buildAlignedMonoPcm(clipAudioChunks, clipDurationsSec, targetSampleRate)
            } else {
                null
            }

            // Step 2: Try video + AAC audio muxing; if AAC fails on unusual hardware, fall back to video-only MP4
            val rendered = runCatching {
                encodeMp4(
                    clips = clips,
                    clipDurationsSec = clipDurationsSec,
                    width = width,
                    height = height,
                    fps = fps,
                    totalDurationSec = totalDurationSec,
                    outputFile = outputFile,
                    monoPcm = mergedPcm,
                    sampleRate = targetSampleRate,
                    enableSubtitles = enableSubtitles,
                    onProgress = onProgress
                )
            }

            if (rendered.isFailure && mergedPcm != null) {
                Log.w(RENDER_TAG, "AAC muxing failed; retrying video-only MP4 render", rendered.exceptionOrNull())
                if (outputFile.exists()) outputFile.delete()
                encodeMp4(
                    clips = clips,
                    clipDurationsSec = clipDurationsSec,
                    width = width,
                    height = height,
                    fps = fps,
                    totalDurationSec = totalDurationSec,
                    outputFile = outputFile,
                    monoPcm = null,
                    sampleRate = targetSampleRate,
                    enableSubtitles = enableSubtitles,
                    onProgress = onProgress
                )
            } else {
                rendered.getOrThrow()
            }

            onProgress("Video MP4 lokal selesai!", 1.0f)
            Result.success(outputFile)
        } catch (e: Exception) {
            Log.e(RENDER_TAG, "Local MP4 render failed", e)
            if (outputFile.exists()) outputFile.delete()
            Result.failure(e)
        } finally {
            tempWavFiles.forEach { runCatching { if (it.exists()) it.delete() } }
        }
    }

    private suspend fun synthesizeClipsWithTts(
        context: Context,
        clips: List<RenderSceneClip>,
        tempFiles: MutableList<File>,
        onProgress: (String, Float) -> Unit
    ): List<PcmAudioChunk?> {
        val tts = initIndonesianTts(context) ?: return List(clips.size) { null }
        val results = MutableList<PcmAudioChunk?>(clips.size) { null }
        try {
            for (i in clips.indices) {
                val clip = clips[i]
                val spokenText = listOf(clip.narration.trim(), clip.dialogue.trim())
                    .filter { it.isNotBlank() }
                    .joinToString(". ")
                    .take(650)
                if (spokenText.isBlank()) continue
                onProgress("Merekam suara adegan ${i + 1}/${clips.size}...", 0.05f + 0.15f * ((i + 1).toFloat() / clips.size))
                val wavFile = File(context.cacheDir, "animora_tts_${UUID.randomUUID()}.wav")
                tempFiles.add(wavFile)
                val ok = synthesizeToFileSuspend(tts, spokenText, wavFile)
                if (ok && wavFile.exists() && wavFile.length() > 44L) {
                    results[i] = readWavPcm(wavFile)
                }
            }
        } catch (e: Exception) {
            Log.w(RENDER_TAG, "TTS synthesis skipped gracefully", e)
        } finally {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
        return results
    }

    private suspend fun initIndonesianTts(context: Context): TextToSpeech? =
        withTimeoutOrNull(6_000L) {
            suspendCancellableCoroutine { cont ->
                var instance: TextToSpeech? = null
                val listener = TextToSpeech.OnInitListener { status ->
                    if (status == TextToSpeech.SUCCESS) {
                        val engine = instance
                        if (engine != null) {
                            val idLocale = Locale.forLanguageTag("id-ID")
                            val langRes = engine.setLanguage(idLocale)
                            if (langRes == TextToSpeech.LANG_MISSING_DATA || langRes == TextToSpeech.LANG_NOT_SUPPORTED) {
                                engine.language = Locale.getDefault()
                            }
                            engine.setSpeechRate(0.95f)
                        }
                        if (cont.isActive) cont.resume(engine)
                    } else {
                        runCatching { instance?.shutdown() }
                        if (cont.isActive) cont.resume(null)
                    }
                }
                try {
                    instance = TextToSpeech(context.applicationContext, listener)
                    cont.invokeOnCancellation { runCatching { instance?.shutdown() } }
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }

    private suspend fun synthesizeToFileSuspend(
        tts: TextToSpeech,
        text: String,
        outputFile: File
    ): Boolean = withTimeoutOrNull(18_000L) {
        suspendCancellableCoroutine { cont ->
            val utteranceId = UUID.randomUUID().toString()
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(true)
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String?) {
                    if (id == utteranceId && cont.isActive) cont.resume(false)
                }

                override fun onError(id: String?, errorCode: Int) {
                    if (id == utteranceId && cont.isActive) cont.resume(false)
                }
            })
            val params = Bundle().apply {
                putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            }
            val code = tts.synthesizeToFile(text, params, outputFile, utteranceId)
            if (code != TextToSpeech.SUCCESS && cont.isActive) {
                cont.resume(false)
            }
        }
    } ?: false

    private fun readWavPcm(file: File): PcmAudioChunk? {
        return runCatching {
            RandomAccessFile(file, "r").use { raf ->
                if (raf.length() < 44L) return null
                val header = ByteArray(44)
                raf.readFully(header)
                val bb = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                val channels = bb.getShort(22).toInt().coerceAtLeast(1)
                val sampleRate = bb.getInt(24).coerceAtLeast(8000)
                val bitsPerSample = bb.getShort(34).toInt()
                if (bitsPerSample != 16) return null

                // Scan for 'data' subchunk
                raf.seek(12)
                var dataSize = 0
                while (raf.filePointer + 8 <= raf.length()) {
                    val idBytes = ByteArray(4)
                    raf.readFully(idBytes)
                    val id = String(idBytes)
                    val sizeBytes = ByteArray(4)
                    raf.readFully(sizeBytes)
                    val size = ByteBuffer.wrap(sizeBytes).order(ByteOrder.LITTLE_ENDIAN).int
                    if (id == "data") {
                        dataSize = size.coerceAtMost((raf.length() - raf.filePointer).toInt())
                        break
                    } else {
                        raf.seek(raf.filePointer + size.coerceAtLeast(0))
                    }
                }
                if (dataSize <= 0) return null
                val pcmBytes = ByteArray(dataSize)
                raf.readFully(pcmBytes)
                val shortCount = dataSize / 2
                val samples = ShortArray(shortCount)
                ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                PcmAudioChunk(samples, sampleRate, channels)
            }
        }.getOrNull()
    }

    private fun buildAlignedMonoPcm(
        chunks: List<PcmAudioChunk?>,
        durationsSec: List<Float>,
        targetSampleRate: Int
    ): ShortArray {
        val totalSamples = (durationsSec.sum() * targetSampleRate).toInt().coerceAtLeast(1)
        val out = ShortArray(totalSamples)
        var cursor = 0
        for (i in durationsSec.indices) {
            val clipSamples = (durationsSec[i] * targetSampleRate).toInt()
            val chunk = chunks.getOrNull(i)
            if (chunk != null && chunk.samples.isNotEmpty()) {
                val monoLen = chunk.samples.size / chunk.channels
                val ratio = chunk.sampleRate.toFloat() / targetSampleRate.toFloat()
                val writable = min(clipSamples, totalSamples - cursor)
                for (j in 0 until writable) {
                    val srcIdx = (j * ratio).toInt()
                    if (srcIdx >= monoLen) break
                    val base = srcIdx * chunk.channels
                    out[cursor + j] = chunk.samples[base]
                }
            }
            cursor += clipSamples
            if (cursor >= totalSamples) break
        }
        return out
    }

    private fun encodeMp4(
        clips: List<RenderSceneClip>,
        clipDurationsSec: List<Float>,
        width: Int,
        height: Int,
        fps: Int,
        totalDurationSec: Float,
        outputFile: File,
        monoPcm: ShortArray?,
        sampleRate: Int,
        enableSubtitles: Boolean,
        onProgress: (String, Float) -> Unit
    ) {
        val videoMime = MediaFormat.MIMETYPE_VIDEO_AVC
        val videoFormat = MediaFormat.createVideoFormat(videoMime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, if (width * height > 720 * 720) 2_600_000 else 1_800_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val videoEncoder = MediaCodec.createEncoderByType(videoMime)
        videoEncoder.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = videoEncoder.createInputSurface()
        videoEncoder.start()

        var audioEncoder: MediaCodec? = null
        if (monoPcm != null && monoPcm.isNotEmpty()) {
            val audioFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
            }
            audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                it.configure(audioFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                it.start()
            }
        }

        var muxer: MediaMuxer? = null
        var muxerStarted = false
        var muxerStopped = false
        var videoTrackIndex = -1
        var audioTrackIndex = -1
        var videoSamplesWritten = 0
        var audioSamplesWritten = 0
        var lastVideoPtsUs = -1L
        var lastAudioPtsUs = -1L
        var audioEosQueued = false
        var renderSucceeded = false
        val frameDurationUs = 1_000_000L / max(1, fps)
        val videoBufferInfo = MediaCodec.BufferInfo()
        val audioBufferInfo = MediaCodec.BufferInfo()
        var pendingVideoFormat: MediaFormat? = null
        var pendingAudioFormat: MediaFormat? = null

        val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        val subtitleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 22, 13, 44)
        }
        val subtitleBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(170, 168, 85, 247)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 180, 254)
            textSize = min(width, height) * 0.030f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = min(width, height) * 0.038f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val totalFrames = max(1, (totalDurationSec * fps).toInt())
        var frameCounter = 0

        try {
            fun maybeStartMuxer() {
                if (muxerStarted) return
                val videoFormatReady = pendingVideoFormat != null
                val audioFormatReady = audioEncoder == null || pendingAudioFormat != null
                if (videoFormatReady && audioFormatReady) {
                    val m = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                    muxer = m
                    videoTrackIndex = m.addTrack(pendingVideoFormat!!)
                    if (audioEncoder != null) {
                        audioTrackIndex = m.addTrack(pendingAudioFormat!!)
                    }
                    m.start()
                    muxerStarted = true
                }
            }

            fun drainVideo(endOfStream: Boolean) {
                if (endOfStream) {
                    videoEncoder.signalEndOfInputStream()
                }
                var tries = 0
                while (true) {
                    val status = videoEncoder.dequeueOutputBuffer(videoBufferInfo, 10_000L)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            tries++
                            if (tries > 40) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (pendingVideoFormat == null) {
                                pendingVideoFormat = videoEncoder.outputFormat
                                maybeStartMuxer()
                            }
                        }
                        status >= 0 -> {
                            val data = videoEncoder.getOutputBuffer(status)
                            val activeMuxer = muxer
                            if (data != null &&
                                videoBufferInfo.size > 0 &&
                                muxerStarted &&
                                activeMuxer != null &&
                                videoTrackIndex >= 0 &&
                                (videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                val nextPts = if (lastVideoPtsUs < 0L) {
                                    videoBufferInfo.presentationTimeUs.coerceAtLeast(0L)
                                } else {
                                    max(lastVideoPtsUs + frameDurationUs, videoBufferInfo.presentationTimeUs)
                                }
                                videoBufferInfo.presentationTimeUs = nextPts
                                lastVideoPtsUs = nextPts
                                data.position(videoBufferInfo.offset)
                                data.limit(videoBufferInfo.offset + videoBufferInfo.size)
                                activeMuxer.writeSampleData(videoTrackIndex, data, videoBufferInfo)
                                videoSamplesWritten++
                            }
                            videoEncoder.releaseOutputBuffer(status, false)
                            if ((videoBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            fun drainAudio(endOfStream: Boolean) {
                val enc = audioEncoder ?: return
                var tries = 0
                while (true) {
                    val status = enc.dequeueOutputBuffer(audioBufferInfo, 5_000L)
                    when {
                        status == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (!endOfStream) break
                            tries++
                            if (tries > 30) break
                        }
                        status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            if (pendingAudioFormat == null) {
                                pendingAudioFormat = enc.outputFormat
                                maybeStartMuxer()
                            }
                        }
                        status >= 0 -> {
                            val data = enc.getOutputBuffer(status)
                            val activeMuxer = muxer
                            if (data != null &&
                                audioBufferInfo.size > 0 &&
                                muxerStarted &&
                                activeMuxer != null &&
                                audioTrackIndex >= 0 &&
                                (audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0
                            ) {
                                val nextPts = if (lastAudioPtsUs < 0L) {
                                    audioBufferInfo.presentationTimeUs.coerceAtLeast(0L)
                                } else {
                                    max(lastAudioPtsUs + 1_000L, audioBufferInfo.presentationTimeUs)
                                }
                                audioBufferInfo.presentationTimeUs = nextPts
                                lastAudioPtsUs = nextPts
                                data.position(audioBufferInfo.offset)
                                data.limit(audioBufferInfo.offset + audioBufferInfo.size)
                                activeMuxer.writeSampleData(audioTrackIndex, data, audioBufferInfo)
                                audioSamplesWritten++
                            }
                            enc.releaseOutputBuffer(status, false)
                            if ((audioBufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                        }
                    }
                }
            }

            // Encode audio chunks in lockstep with video frames; never queue EOS twice
            var audioOffset = 0
            val feedAudioChunk: () -> Unit = {
                val enc = audioEncoder
                if (enc != null && monoPcm != null && !audioEosQueued && audioOffset < monoPcm.size) {
                    val inIdx = enc.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val buf = enc.getInputBuffer(inIdx)
                        if (buf != null) {
                            buf.clear()
                            val maxShorts = min(buf.remaining() / 2, monoPcm.size - audioOffset)
                            val ptsUs = (audioOffset.toLong() * 1_000_000L) / sampleRate
                            for (s in 0 until maxShorts) {
                                val v = monoPcm[audioOffset + s].toInt()
                                buf.put((v and 0xFF).toByte())
                                buf.put(((v shr 8) and 0xFF).toByte())
                            }
                            audioOffset += maxShorts
                            val isLast = audioOffset >= monoPcm.size
                            val flags = if (isLast) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                            if (isLast) audioEosQueued = true
                            enc.queueInputBuffer(inIdx, 0, maxShorts * 2, ptsUs, flags)
                        }
                    }
                    drainAudio(false)
                }
            }

            // Prime audio encoder output format so video keyframes aren't dropped waiting for muxer start
            if (audioEncoder != null && monoPcm != null) {
                var primeTries = 0
                while (pendingAudioFormat == null && primeTries < 12) {
                    feedAudioChunk()
                    if (pendingAudioFormat == null) drainAudio(false)
                    primeTries++
                }
            }

            for (clipIdx in clips.indices) {
                val clip = clips[clipIdx]
                val clipFrames = max(fps * 2, (clipDurationsSec[clipIdx] * fps).toInt())
                val motion = VideoRenderPlanner.pickMotion(clip.motionPrompt, clipIdx)
                val subtitleText = if (enableSubtitles) {
                    clip.dialogue.ifBlank { clip.narration }.trim().take(180)
                } else {
                    ""
                }
                val sceneBadge = "Adegan ${clipIdx + 1}/${clips.size} • ${clip.title.take(36)}"

                for (f in 0 until clipFrames) {
                    val progress = f.toFloat() / max(1, clipFrames - 1).toFloat()
                    val canvas = inputSurface.lockCanvas(null)
                    try {
                        drawAnimatedFrame(
                            canvas = canvas,
                            width = width,
                            height = height,
                            bitmap = clip.bitmap,
                            motion = motion,
                            progress = progress,
                            sceneBadge = sceneBadge,
                            subtitleText = subtitleText,
                            imagePaint = imagePaint,
                            scrimPaint = scrimPaint,
                            subtitleBgPaint = subtitleBgPaint,
                            subtitleBorderPaint = subtitleBorderPaint,
                            titlePaint = titlePaint,
                            bodyPaint = bodyPaint
                        )
                    } finally {
                        inputSurface.unlockCanvasAndPost(canvas)
                    }

                    feedAudioChunk()
                    drainVideo(false)

                    frameCounter++
                    if (frameCounter % 10 == 0 || frameCounter == totalFrames) {
                        val overall = 0.22f + 0.73f * (frameCounter.toFloat() / totalFrames.coerceAtLeast(1))
                        onProgress(
                            "Merender adegan ${clipIdx + 1}/${clips.size} (${(overall * 100).toInt()}%)...",
                            overall.coerceIn(0f, 0.96f)
                        )
                    }
                }
            }

            // Finish remaining audio samples without queueing EOS twice
            if (audioEncoder != null && monoPcm != null) {
                var safety = 0
                while (audioOffset < monoPcm.size && !audioEosQueued && safety < 4000) {
                    feedAudioChunk()
                    safety++
                }
                if (!audioEosQueued) {
                    val endIdx = audioEncoder.dequeueInputBuffer(10_000L)
                    if (endIdx >= 0) {
                        val ptsUs = (audioOffset.toLong() * 1_000_000L) / sampleRate
                        audioEncoder.queueInputBuffer(endIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        audioEosQueued = true
                    }
                }
                drainAudio(true)
            }

            drainVideo(true)

            if (!muxerStarted || muxer == null) {
                throw IllegalStateException("MediaMuxer gagal dimulai (videoFormat=${pendingVideoFormat != null}, audioFormat=${pendingAudioFormat != null}).")
            }
            if (videoSamplesWritten == 0) {
                throw IllegalStateException("Tidak ada frame video yang berhasil ditulis ke MP4.")
            }
            if (audioEncoder != null && audioSamplesWritten == 0) {
                throw IllegalStateException("Tidak ada sampel audio AAC yang berhasil ditulis ke MP4.")
            }

            muxer!!.stop()
            muxerStopped = true
            renderSucceeded = true
        } finally {
            runCatching { videoEncoder.stop() }
            runCatching { videoEncoder.release() }
            runCatching { inputSurface.release() }
            runCatching { audioEncoder?.stop() }
            runCatching { audioEncoder?.release() }
            val m = muxer
            if (m != null) {
                if (muxerStarted && !muxerStopped) {
                    val hasWritableTracks = videoSamplesWritten > 0 &&
                        (audioEncoder == null || audioSamplesWritten > 0)
                    if (hasWritableTracks) {
                        runCatching { m.stop() }
                    }
                }
                runCatching { m.release() }
            }
            if (!renderSucceeded && outputFile.exists()) {
                runCatching { outputFile.delete() }
            }
        }
    }

    private fun drawAnimatedFrame(
        canvas: Canvas,
        width: Int,
        height: Int,
        bitmap: Bitmap,
        motion: KenBurnsMotion,
        progress: Float,
        sceneBadge: String,
        subtitleText: String,
        imagePaint: Paint,
        scrimPaint: Paint,
        subtitleBgPaint: Paint,
        subtitleBorderPaint: Paint,
        titlePaint: TextPaint,
        bodyPaint: TextPaint
    ) {
        canvas.drawColor(Color.rgb(15, 8, 30))

        // Smooth Ken Burns matrix
        val scaleStart: Float
        val scaleEnd: Float
        val panXStart: Float
        val panXEnd: Float
        when (motion) {
            KenBurnsMotion.ZOOM_IN -> {
                scaleStart = 1.0f; scaleEnd = 1.14f; panXStart = 0f; panXEnd = 0f
            }
            KenBurnsMotion.ZOOM_OUT -> {
                scaleStart = 1.14f; scaleEnd = 1.0f; panXStart = 0f; panXEnd = 0f
            }
            KenBurnsMotion.PAN_LEFT -> {
                scaleStart = 1.12f; scaleEnd = 1.12f; panXStart = 0.04f; panXEnd = -0.04f
            }
            KenBurnsMotion.PAN_RIGHT -> {
                scaleStart = 1.12f; scaleEnd = 1.12f; panXStart = -0.04f; panXEnd = 0.04f
            }
        }

        val scaleFactor = scaleStart + (scaleEnd - scaleStart) * progress
        val panX = (panXStart + (panXEnd - panXStart) * progress) * width

        val baseScale = max(
            width.toFloat() / bitmap.width.coerceAtLeast(1),
            height.toFloat() / bitmap.height.coerceAtLeast(1)
        )
        val totalScale = baseScale * scaleFactor
        val dx = (width - bitmap.width * totalScale) / 2f + panX
        val dy = (height - bitmap.height * totalScale) / 2f

        val matrix = Matrix().apply {
            setScale(totalScale, totalScale)
            postTranslate(dx, dy)
        }
        canvas.drawBitmap(bitmap, matrix, imagePaint)

        // Scene badge pill at top-left
        val padH = width * 0.04f
        val topPad = height * 0.045f
        val badgeTextWidth = titlePaint.measureText(sceneBadge)
        val badgeRect = RectF(
            padH,
            topPad,
            min(width - padH, padH + badgeTextWidth + 36f),
            topPad + titlePaint.textSize + 24f
        )
        canvas.drawRoundRect(badgeRect, 20f, 20f, subtitleBgPaint)
        canvas.drawRoundRect(badgeRect, 20f, 20f, subtitleBorderPaint)
        canvas.drawText(
            sceneBadge,
            badgeRect.left + 18f,
            badgeRect.centerY() + titlePaint.textSize * 0.34f,
            titlePaint
        )

        // Subtitle rounded pill at bottom
        if (subtitleText.isNotBlank()) {
            val maxTextWidth = (width * 0.84f).toInt().coerceAtLeast(120)
            val layout = StaticLayout.Builder
                .obtain(subtitleText, 0, subtitleText.length, bodyPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.1f)
                .setMaxLines(4)
                .build()

            val pillPaddingH = 26f
            val pillPaddingV = 18f
            val bottomMargin = height * 0.06f
            val pillTop = height - bottomMargin - layout.height - pillPaddingV * 2f
            val pillRect = RectF(
                (width - maxTextWidth) / 2f - pillPaddingH,
                pillTop,
                (width + maxTextWidth) / 2f + pillPaddingH,
                height - bottomMargin
            )
            canvas.drawRoundRect(pillRect, 24f, 24f, subtitleBgPaint)
            canvas.drawRoundRect(pillRect, 24f, 24f, subtitleBorderPaint)

            canvas.save()
            canvas.translate((width - maxTextWidth) / 2f, pillTop + pillPaddingV)
            layout.draw(canvas)
            canvas.restore()
        }

        // Smooth fade-in and fade-out at clip boundaries
        val fadeFraction = 0.08f
        val fadeAlpha = when {
            progress < fadeFraction -> ((1f - progress / fadeFraction) * 200f).toInt().coerceIn(0, 200)
            progress > 1f - fadeFraction -> (((progress - (1f - fadeFraction)) / fadeFraction) * 200f).toInt().coerceIn(0, 200)
            else -> 0
        }
        if (fadeAlpha > 0) {
            scrimPaint.color = Color.argb(fadeAlpha, 15, 8, 30)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrimPaint)
        }
    }
}
