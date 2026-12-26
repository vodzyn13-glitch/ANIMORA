package com.example.data.repository

import android.content.Context
import com.example.data.model.ImageAsset
import com.example.data.model.StoryProject
import com.example.data.model.VideoAsset
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID

class StudioRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirebaseFirestore.getInstance())

    companion object {
        // Penyimpanan lokal in-memory agar Mode Lokal (Rp 0) tidak pernah hang di Firestore .await()
        private val projectsFlow = MutableStateFlow<List<StoryProject>>(emptyList())
        private val imagesFlow = MutableStateFlow<List<ImageAsset>>(emptyList())
        private val videosFlow = MutableStateFlow<List<VideoAsset>>(emptyList())
    }

    fun observeProjects(uid: String): Flow<List<StoryProject>> =
        projectsFlow.map { list ->
            list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        }

    fun observeImages(uid: String): Flow<List<ImageAsset>> =
        imagesFlow.map { list ->
            list.sortedByDescending { it.createdAt?.seconds ?: 0L }
        }

    fun observeVideos(uid: String): Flow<List<VideoAsset>> =
        videosFlow.map { list ->
            list.sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
        }

    suspend fun createProject(project: StoryProject): Result<String> {
        val newId = project.id.ifBlank { UUID.randomUUID().toString() }
        val now = Timestamp.now()
        val saved = project.copy(
            id = newId,
            userId = "local_user",
            createdAt = now,
            updatedAt = now
        )
        projectsFlow.update { listOf(saved) + it }
        return Result.success(newId)
    }

    suspend fun updateProjectFields(
        projectId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val now = Timestamp.now()
        projectsFlow.update { list ->
            list.map { p ->
                if (p.id != projectId) p
                else p.copy(
                    title = (updates["title"] as? String) ?: p.title,
                    status = (updates["status"] as? String) ?: p.status,
                    coverImagePath = (updates["coverImagePath"] as? String) ?: p.coverImagePath,
                    imageCount = (updates["imageCount"] as? Long) ?: p.imageCount,
                    videoCount = (updates["videoCount"] as? Long) ?: p.videoCount,
                    estimatedCostUsd = (updates["estimatedCostUsd"] as? Double) ?: p.estimatedCostUsd,
                    updatedAt = now
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        projectsFlow.update { list -> list.filterNot { it.id == projectId } }
        return Result.success(Unit)
    }

    suspend fun saveImage(asset: ImageAsset): Result<String> {
        val newId = asset.id.ifBlank { UUID.randomUUID().toString() }
        val now = Timestamp.now()
        val saved = asset.copy(
            id = newId,
            userId = "local_user",
            createdAt = now
        )
        imagesFlow.update { listOf(saved) + it }
        return Result.success(newId)
    }

    suspend fun deleteImage(imageId: String): Result<Unit> {
        imagesFlow.update { list -> list.filterNot { it.id == imageId } }
        return Result.success(Unit)
    }

    suspend fun saveVideo(asset: VideoAsset): Result<String> {
        val newId = asset.id.ifBlank { UUID.randomUUID().toString() }
        val now = Timestamp.now()
        val saved = asset.copy(
            id = newId,
            userId = "local_user",
            createdAt = now,
            updatedAt = now
        )
        videosFlow.update { listOf(saved) + it }
        return Result.success(newId)
    }

    suspend fun updateVideoFields(
        videoId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        val now = Timestamp.now()
        videosFlow.update { list ->
            list.map { v ->
                if (v.id != videoId) v
                else v.copy(
                    status = (updates["status"] as? String) ?: v.status,
                    progressPercent = (updates["progressPercent"] as? Long) ?: v.progressPercent,
                    localFilePath = (updates["localFilePath"] as? String) ?: v.localFilePath,
                    videoUri = (updates["videoUri"] as? String) ?: v.videoUri,
                    errorMessage = (updates["errorMessage"] as? String) ?: v.errorMessage,
                    updatedAt = now
                )
            }
        }
        return Result.success(Unit)
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> {
        videosFlow.update { list -> list.filterNot { it.id == videoId } }
        return Result.success(Unit)
    }
}
