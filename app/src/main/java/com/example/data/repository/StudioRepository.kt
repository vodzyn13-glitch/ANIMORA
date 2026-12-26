package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.ImageAsset
import com.example.data.model.StoryProject
import com.example.data.model.VideoAsset
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class StudioRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk dengan Google terlebih dahulu.")

    private fun userProjectsCol(uid: String) = db.collection("users").document(uid).collection("projects")
    private fun userImagesCol(uid: String) = db.collection("users").document(uid).collection("images")
    private fun userVideosCol(uid: String) = db.collection("users").document(uid).collection("videos")

    private fun <T> safeObserve(
        uid: String,
        path: String,
        flow: Flow<T>
    ): Flow<T> = flow.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    fun observeProjects(uid: String): Flow<List<StoryProject>> = flow {
        val path = "users/$uid/projects"
        emitAll(
            safeObserve(
                uid = uid,
                path = path,
                flow = userProjectsCol(uid).snapshots().map { snapshot ->
                    snapshot.toObjects(
                        StoryProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
            )
        )
    }

    fun observeImages(uid: String): Flow<List<ImageAsset>> = flow {
        val path = "users/$uid/images"
        emitAll(
            safeObserve(
                uid = uid,
                path = path,
                flow = userImagesCol(uid).snapshots().map { snapshot ->
                    snapshot.toObjects(
                        ImageAsset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
            )
        )
    }

    fun observeVideos(uid: String): Flow<List<VideoAsset>> = flow {
        val path = "users/$uid/videos"
        emitAll(
            safeObserve(
                uid = uid,
                path = path,
                flow = userVideosCol(uid).snapshots().map { snapshot ->
                    snapshot.toObjects(
                        VideoAsset::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
            )
        )
    }

    suspend fun createProject(project: StoryProject): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects"
        return try {
            val uid = requireUserId()
            val docRef = userProjectsCol(uid).document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to project.title.ifBlank { "Proyek Baru" }.take(120),
                "topic" to project.topic.take(200),
                "premise" to project.premise.take(1000),
                "style" to project.style.ifBlank { "3D Kartun" }.take(80),
                "aspectRatio" to project.aspectRatio,
                "status" to project.status,
                "narration" to project.narration.take(16000),
                "dialogueSummary" to project.dialogueSummary.take(12000),
                "environment" to project.environment.take(2000),
                "characters" to project.characters.take(10).map { it.toMap() },
                "supportingCharacters" to project.supportingCharacters.take(10).map { it.toMap() },
                "scenes" to project.scenes.take(12).map { it.toMap() },
                "imageCount" to project.imageCount.coerceIn(0L, 500L),
                "videoCount" to project.videoCount.coerceIn(0L, 500L),
                "estimatedCostUsd" to project.estimatedCostUsd.coerceIn(0.0, 1000.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (project.coverImagePath.isNotBlank()) {
                payload["coverImagePath"] = project.coverImagePath.take(500)
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectFields(
        projectId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "ID proyek tidak boleh kosong." }
            val docRef = userProjectsCol(uid).document(projectId)
            docPath = docRef.path
            val safeUpdates = updates.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                remove("id")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            val docRef = userProjectsCol(uid).document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveImage(asset: ImageAsset): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/images"
        return try {
            val uid = requireUserId()
            val docRef = userImagesCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to asset.projectId.take(128),
                "title" to asset.title.ifBlank { "Visual AI" }.take(120),
                "prompt" to asset.prompt.ifBlank { "Cartoon illustration" }.take(2500),
                "mode" to asset.mode,
                "modelName" to asset.modelName.take(80),
                "aspectRatio" to asset.aspectRatio,
                "resolution" to asset.resolution,
                "localFilePath" to asset.localFilePath.take(500),
                "characterName" to asset.characterName.take(120),
                "sceneNumber" to asset.sceneNumber.coerceIn(0L, 50L),
                "estimatedCostUsd" to asset.estimatedCostUsd.coerceIn(0.0, 50.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteImage(imageId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/images/$imageId"
        return try {
            val uid = requireUserId()
            val docRef = userImagesCol(uid).document(imageId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveVideo(asset: VideoAsset): Result<String> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos"
        return try {
            val uid = requireUserId()
            val docRef = userVideosCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "projectId" to asset.projectId.take(128),
                "title" to asset.title.ifBlank { "Klip Veo" }.take(120),
                "prompt" to asset.prompt.ifBlank { "Animated cartoon video clip" }.take(2500),
                "mode" to asset.mode,
                "modelName" to asset.modelName.take(80),
                "aspectRatio" to asset.aspectRatio,
                "resolution" to asset.resolution,
                "durationSeconds" to asset.durationSeconds.coerceIn(4L, 300L),
                "status" to asset.status,
                "progressPercent" to asset.progressPercent.coerceIn(0L, 100L),
                "operationName" to asset.operationName.take(500),
                "videoUri" to asset.videoUri.take(1000),
                "localFilePath" to asset.localFilePath.take(500),
                "sourceImagePath" to asset.sourceImagePath.take(500),
                "errorMessage" to asset.errorMessage.take(1000),
                "estimatedCostUsd" to asset.estimatedCostUsd.coerceIn(0.0, 100.0),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateVideoFields(
        videoId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            require(videoId.isNotBlank()) { "ID video tidak boleh kosong." }
            val docRef = userVideosCol(uid).document(videoId)
            docPath = docRef.path
            val safeUpdates = updates.toMutableMap().apply {
                remove("userId")
                remove("createdAt")
                remove("id")
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            val docRef = userVideosCol(uid).document(videoId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
