package com.example.core

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object MediaStorage {
    private const val IMAGES_DIR = "animora_images"
    private const val VIDEOS_DIR = "animora_videos"
    private const val MAX_INLINE_DIMENSION = 1280

    private fun ensureDir(context: Context, name: String): File {
        val dir = File(context.filesDir, name)
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun saveBitmapLocally(context: Context, bitmap: Bitmap, prefix: String = "img"): String =
        withContext(Dispatchers.IO) {
            val dir = ensureDir(context, IMAGES_DIR)
            val file = File(dir, "${prefix}_${UUID.randomUUID().toString().take(8)}.png")
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            file.absolutePath
        }

    suspend fun loadBitmapFromPath(path: String): Bitmap? = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext null
        val file = File(path)
        if (!file.exists()) return@withContext null
        BitmapFactory.decodeFile(file.absolutePath)
    }

    suspend fun loadScaledBitmapFromUri(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, boundsOpts)
                }
                var sampleSize = 1
                val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                while (maxSide / sampleSize > MAX_INLINE_DIMENSION) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, decodeOpts)
                }
            } catch (_: Exception) {
                null
            }
        }

    fun cropBitmapToAspectRatio(source: Bitmap, targetRatio: Float): Bitmap {
        if (source.width <= 0 || source.height <= 0 || targetRatio <= 0f) return source
        val srcRatio = source.width.toFloat() / source.height.toFloat()
        if (kotlin.math.abs(srcRatio - targetRatio) < 0.02f) return source
        return if (srcRatio > targetRatio) {
            val newWidth = (source.height * targetRatio).toInt().coerceIn(1, source.width)
            val x = (source.width - newWidth) / 2
            Bitmap.createBitmap(source, x, 0, newWidth, source.height)
        } else {
            val newHeight = (source.width / targetRatio).toInt().coerceIn(1, source.height)
            val y = (source.height - newHeight) / 2
            Bitmap.createBitmap(source, 0, y, source.width, newHeight)
        }
    }

    suspend fun saveVideoBytesLocally(
        context: Context,
        bytes: ByteArray,
        prefix: String = "veo"
    ): String = withContext(Dispatchers.IO) {
        val dir = ensureDir(context, VIDEOS_DIR)
        val file = File(dir, "${prefix}_${UUID.randomUUID().toString().take(8)}.mp4")
        FileOutputStream(file).use { out -> out.write(bytes) }
        file.absolutePath
    }

    suspend fun deleteLocalFile(path: String) = withContext(Dispatchers.IO) {
        if (path.isBlank()) return@withContext
        val file = File(path)
        if (file.exists()) file.delete()
    }

    /** Export local image to the device Gallery using zero-permission MediaStore. */
    suspend fun exportImageToGallery(context: Context, localPath: String, title: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val source = File(localPath)
                if (!source.exists()) {
                    return@withContext Result.failure(IllegalStateException("File gambar lokal tidak ditemukan."))
                }
                val safeTitle = title.replace(Regex("[^a-zA-Z0-9_\\- ]"), "").trim().ifBlank { "animora_image" }
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, "${safeTitle}_${System.currentTimeMillis()}.png")
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AnimoraAI")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membuat entri galeri."))
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Gagal menulis gambar ke galeri."))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                Result.success(uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /** Export local MP4 video to device Movies using zero-permission MediaStore. */
    suspend fun exportVideoToGallery(context: Context, localPath: String, title: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            try {
                val source = File(localPath)
                if (!source.exists()) {
                    return@withContext Result.failure(IllegalStateException("File video lokal tidak ditemukan."))
                }
                val safeTitle = title.replace(Regex("[^a-zA-Z0-9_\\- ]"), "").trim().ifBlank { "animora_video" }
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, "${safeTitle}_${System.currentTimeMillis()}.mp4")
                    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/AnimoraAI")
                        put(MediaStore.Video.Media.IS_PENDING, 1)
                    }
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Gagal membuat entri video."))
                resolver.openOutputStream(uri)?.use { out ->
                    source.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Gagal menulis video ke galeri."))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                }
                Result.success(uri)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun getLocalStorageStats(context: Context): Pair<Long, Long> = withContext(Dispatchers.IO) {
        val imagesBytes = dirSizeBytes(ensureDir(context, IMAGES_DIR))
        val videosBytes = dirSizeBytes(ensureDir(context, VIDEOS_DIR))
        imagesBytes to videosBytes
    }

    suspend fun getCacheSizeBytes(context: Context): Long = withContext(Dispatchers.IO) {
        dirSizeBytes(context.cacheDir)
    }

    suspend fun clearAppCache(context: Context): Long = withContext(Dispatchers.IO) {
        val cacheDir = context.cacheDir
        val freed = dirSizeBytes(cacheDir)
        cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        freed
    }

    private fun dirSizeBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.listFiles()?.forEach { file ->
            total += if (file.isDirectory) dirSizeBytes(file) else file.length()
        }
        return total
    }
}
