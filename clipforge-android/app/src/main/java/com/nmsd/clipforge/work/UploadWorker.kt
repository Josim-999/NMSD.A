package com.nmsd.clipforge.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.UploadState
import com.nmsd.clipforge.youtube.YouTubeApi
import kotlinx.coroutines.CancellationException
import java.io.File
import java.util.concurrent.TimeUnit

/** Uploads one clip to YouTube. Uploads are chained so "Upload all" goes one by one. */
class UploadWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    data class Request(
        val projectId: String, val clipId: String, val title: String, val description: String,
        val tags: List<String>, val privacy: String, val publishAtIso: String?, val madeForKids: Boolean, val language: String?,
    )

    companion object {
        fun enqueue(context: Context, r: Request) {
            ProjectRepository.updateClip(r.projectId, r.clipId) { it.copy(upload = UploadState("queued", 0f)) }
            val work = OneTimeWorkRequestBuilder<UploadWorker>()
                .setInputData(workDataOf(
                    "projectId" to r.projectId, "clipId" to r.clipId, "title" to r.title, "description" to r.description,
                    "tags" to r.tags.joinToString("\u0001"), "privacy" to r.privacy, "publishAt" to r.publishAtIso,
                    "kids" to r.madeForKids, "lang" to r.language,
                ))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag("upload").addTag("upload_${r.clipId}")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork("uploads", ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        }
    }

    private val notifId get() = 5000 + ((inputData.getString("clipId") ?: "").hashCode() and 0xfff)

    override suspend fun getForegroundInfo() = Notifications.foreground(applicationContext, notifId, Notifications.CH_UPLOAD,
        "Uploading to YouTube", inputData.getString("title") ?: "", null, inputData.getString("projectId"))

    override suspend fun doWork(): Result {
        val pid = inputData.getString("projectId")!!
        val cid = inputData.getString("clipId")!!
        val title = inputData.getString("title") ?: ""
        val clip = ProjectRepository.get(pid)?.clips?.firstOrNull { it.id == cid } ?: return Result.failure()
        val file = clip.outputPath?.let(::File)?.takeIf { it.exists() } ?: run {
            ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("failed", error = "Rendered clip file not found")) }
            return Result.failure()
        }
        return try {
            runCatching { setForeground(Notifications.foreground(applicationContext, notifId, Notifications.CH_UPLOAD, "Uploading to YouTube", title, 0f, pid)) }
            ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("uploading", 0f)) }
            var last = 0L
            val id = YouTubeApi.upload(
                file, title, inputData.getString("description") ?: "",
                (inputData.getString("tags") ?: "").split("\u0001").filter { it.isNotBlank() },
                inputData.getString("privacy") ?: "public", inputData.getString("publishAt"),
                inputData.getBoolean("kids", false), inputData.getString("lang"),
            ) { prog ->
                val now = System.currentTimeMillis()
                if (now - last > 500) {
                    last = now
                    ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("uploading", prog)) }
                    runCatching { setForegroundAsync(Notifications.foreground(applicationContext, notifId, Notifications.CH_UPLOAD, "Uploading to YouTube", title, prog, pid)) }
                }
            }
            ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("done", 1f, videoId = id)) }
            Notifications.done(applicationContext, notifId + 1, "Uploaded to YouTube ✅", title, pid)
            Result.success()
        } catch (e: CancellationException) {
            ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("idle")) }
            throw e
        } catch (e: Throwable) {
            val transient = e is java.io.IOException && e !is com.nmsd.clipforge.ai.ApiException
            if (transient && runAttemptCount < 3) {
                ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("queued", error = "Network issue, retrying…")) }
                return Result.retry()
            }
            ProjectRepository.updateClip(pid, cid) { it.copy(upload = UploadState("failed", error = e.message ?: e.toString())) }
            // Don't block the rest of the queue.
            Result.success()
        }
    }
}
