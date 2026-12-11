package com.nmsd.clipforge.work

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.nmsd.clipforge.ai.ApiException
import com.nmsd.clipforge.ai.CaptionService
import com.nmsd.clipforge.ai.GeminiClient
import com.nmsd.clipforge.ai.GroqClient
import com.nmsd.clipforge.ai.ViralAnalyzer
import com.nmsd.clipforge.data.Clip
import com.nmsd.clipforge.data.Project
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.ProjectStatus
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.media.CaptionStyles
import com.nmsd.clipforge.media.ClipRenderer
import com.nmsd.clipforge.media.FaceTracker
import com.nmsd.clipforge.media.GraphicsSpec
import com.nmsd.clipforge.media.MediaUtils
import com.nmsd.clipforge.media.YouTubeDownloader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File

/** The full pipeline: fetch -> AI viral analysis -> captions -> smart reframe -> render with motion graphics. */
@UnstableApi
class ProcessingWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    companion object {
        fun start(context: Context, projectId: String, onlyClipId: String? = null) {
            val req = OneTimeWorkRequestBuilder<ProcessingWorker>()
                .setInputData(workDataOf("projectId" to projectId, "clipId" to onlyClipId))
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag("process")
                .build()
            // One project at a time; re-renders queue behind the running job.
            WorkManager.getInstance(context).enqueueUniqueWork("process", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
        }
    }

    private val projectId get() = inputData.getString("projectId")!!
    @Volatile private var lastDlUpdate = 0L
    private val notifId get() = 1000 + (projectId.hashCode() and 0xfff)

    private suspend fun status(status: ProjectStatus, text: String, progress: Float) {
        ProjectRepository.update(projectId) { it.copy(status = status, statusText = text, progress = progress, error = null) }
        runCatching { setForeground(Notifications.foreground(applicationContext, notifId, Notifications.CH_PROCESS, "ClipForge AI", text, progress, projectId)) }
    }

    override suspend fun getForegroundInfo() =
        Notifications.foreground(applicationContext, notifId, Notifications.CH_PROCESS, "ClipForge AI", "Working…", null, projectId)

    override suspend fun doWork(): Result {
        val p0 = ProjectRepository.get(projectId) ?: return Result.failure()
        val cfg = SecureStore.config.value
        return try {
            if (!cfg.aiReady) throw ApiException(401, "Add your free Gemini API key in Settings first.")
            val gemini = GeminiClient(cfg.geminiKey, cfg.geminiModel)
            val groq = cfg.groqKey.takeIf { it.isNotBlank() }?.let { GroqClient(it) }
            val onlyClip = inputData.getString("clipId")
            if (onlyClip != null) {
                renderAll(gemini, groq, onlyClip)
            } else {
                runPipeline(p0, gemini, groq)
            }
            val p = ProjectRepository.get(projectId)!!
            val ok = p.clips.count { it.renderStatus == "done" }
            ProjectRepository.update(projectId) { it.copy(status = ProjectStatus.DONE, progress = 1f, statusText = "$ok clips ready") }
            if (onlyClip == null) Notifications.done(applicationContext, notifId + 1, "Your clips are ready 🎬", "$ok viral clips from \"${p.title}\"", projectId)
            Result.success()
        } catch (e: CancellationException) {
            ProjectRepository.update(projectId) { it.copy(status = ProjectStatus.FAILED, statusText = "Stopped", error = "Stopped - tap Resume to continue") }
            throw e
        } catch (e: Throwable) {
            ProjectRepository.update(projectId) { it.copy(status = ProjectStatus.FAILED, statusText = "Failed", error = e.message ?: e.toString()) }
            Notifications.done(applicationContext, notifId + 1, "Clip job failed", e.message ?: "Unknown error", projectId)
            Result.failure()
        }
    }

    private suspend fun runPipeline(p0: Project, gemini: GeminiClient, groq: GroqClient?) {
        val dir = ProjectRepository.dir(projectId)
        var p = p0

        // ---------- 1. source ----------
        if (p.sourceType == "youtube") {
            val url = YouTubeDownloader.canonicalUrl(p.sourceUrl!!)
            if (p.durationSec <= 0) {
                status(ProjectStatus.FETCHING, "Reading video info…", 0.02f)
                val info = YouTubeDownloader.info(applicationContext, url)
                p = ProjectRepository.update(projectId) { it.copy(title = info.title, durationSec = info.durationSec, thumbnailUrl = info.thumbnail) }!!
            }
            coroutineScope {
                val download = async(Dispatchers.IO) {
                    if (p.localVideoPath != null && File(p.localVideoPath!!).exists()) File(p.localVideoPath!!)
                    else YouTubeDownloader.download(applicationContext, url, dir, "dl_$projectId") { prog, _ ->
                        val now = System.currentTimeMillis()
                        if (now - lastDlUpdate < 1000) return@download
                        lastDlUpdate = now
                        val cur = ProjectRepository.get(projectId)
                        if (cur != null && cur.status == ProjectStatus.DOWNLOADING)
                            ProjectRepository.update(projectId) { it.copy(statusText = "Downloading video ${(prog * 100).toInt()}%", progress = 0.2f + prog * 0.1f) }
                    }.also { f -> ProjectRepository.update(projectId) { it.copy(localVideoPath = f.absolutePath) } }
                }
                if (p.clips.isEmpty()) {
                    status(ProjectStatus.ANALYZING, "AI is watching the whole video…", 0.05f)
                    val analyzer = ViralAnalyzer(gemini)
                    val result = try {
                        analyzer.analyze(url, null, p.durationSec, p.settings) { msg -> ProjectRepository.update(projectId) { it.copy(statusText = msg) } }
                    } catch (e: ApiException) {
                        if (e.code !in 400..499 || e.code == 401 || e.code == 429) throw e
                        // Private/unlisted/age-restricted links can't be read by URL: analyse the downloaded file instead.
                        status(ProjectStatus.DOWNLOADING, "Downloading video for AI analysis…", 0.15f)
                        val file = download.await()
                        analyzeFile(analyzer, gemini, file, p)
                    }
                    saveAnalysis(analyzer, result)
                }
                status(ProjectStatus.DOWNLOADING, "Downloading video…", 0.2f)
                download.await()
            }
        } else {
            val src = File(dir, "source.mp4")
            if (p.localVideoPath == null || !src.exists()) {
                status(ProjectStatus.FETCHING, "Importing video…", 0.02f)
                withContext(Dispatchers.IO) {
                    MediaUtils.copyUri(applicationContext, Uri.parse(p.sourceUri), src) { prog ->
                        ProjectRepository.update(projectId) { it.copy(progress = 0.02f + prog * 0.05f, statusText = "Importing video ${(prog * 100).toInt()}%") }
                    }
                }
                val meta = MediaUtils.meta(src)
                p = ProjectRepository.update(projectId) { it.copy(localVideoPath = src.absolutePath, durationSec = meta.durationSec) }!!
            }
            if (p.clips.isEmpty()) {
                val analyzer = ViralAnalyzer(gemini)
                saveAnalysis(analyzer, analyzeFile(analyzer, gemini, src, p))
            }
        }
        renderAll(gemini, groq, null)
    }

    private suspend fun analyzeFile(analyzer: ViralAnalyzer, gemini: GeminiClient, file: File, p: Project) = run {
        status(ProjectStatus.ANALYZING, "Uploading to AI…", 0.08f)
        val gf = gemini.uploadFile(file, "video/mp4") { prog ->
            ProjectRepository.update(projectId) { it.copy(statusText = "Uploading to AI ${(prog * 100).toInt()}%", progress = 0.08f + prog * 0.1f) }
        }
        status(ProjectStatus.ANALYZING, "AI is watching the whole video…", 0.2f)
        val dur = if (p.durationSec > 0) p.durationSec else MediaUtils.meta(file).durationSec
        analyzer.analyze(gf.uri, gf.mimeType, dur, p.settings) { msg -> ProjectRepository.update(projectId) { it.copy(statusText = msg) } }
    }

    private fun saveAnalysis(analyzer: ViralAnalyzer, result: com.nmsd.clipforge.ai.AnalysisResult) {
        if (result.clips.isEmpty()) throw IllegalStateException("The AI found no usable clips in this video. Try a longer video or different settings.")
        ProjectRepository.update(projectId) {
            it.copy(clips = analyzer.toClips(result), detectedLanguage = result.detected_language.ifBlank { null },
                contentType = result.content_type, summary = result.video_summary)
        }
    }

    private suspend fun renderAll(gemini: GeminiClient, groq: GroqClient?, onlyClipId: String?) {
        val p = ProjectRepository.get(projectId)!!
        val source = File(p.localVideoPath ?: throw IllegalStateException("Source video missing - resume the project to download it again"))
        if (!source.exists()) throw IllegalStateException("Source video was deleted - create the project again")
        val meta = MediaUtils.meta(source)
        val targets = p.clips.filter { if (onlyClipId != null) it.id == onlyClipId else it.renderStatus != "done" }
        val captionService = CaptionService(gemini, groq)
        val clipsDir = File(ProjectRepository.dir(projectId), "clips")

        targets.forEachIndexed { i, clip0 ->
            val base = 0.3f + 0.7f * i / targets.size
            val span = 0.7f / targets.size
            val label = "Clip ${i + 1}/${targets.size}"
            var clip = clip0
            try {
                ProjectRepository.updateClip(projectId, clip.id) { it.copy(renderStatus = "rendering", renderError = null) }
                val settings = p.settings
                val style = CaptionStyles.byId(clip.styleOverride ?: settings.captionStyle)

                // ---------- captions ----------
                if (settings.captionsEnabled && (!clip.captionsReady || clip.captionLanguage != settings.captionLanguage)) {
                    status(ProjectStatus.RENDERING, "$label · transcribing captions", base)
                    val audio = File(clipsDir, "${clip.id}.m4a")
                    try {
                        ClipRenderer.exportAudio(applicationContext, source, clip.start, clip.end, audio)
                        val cap = captionService.captions(audio, settings.captionLanguage, p.detectedLanguage, style.maxWords)
                        clip = ProjectRepository.updateClip(projectId, clip.id) {
                            it.copy(captions = cap.lines, emojiMoments = cap.emojis, captionsReady = true, captionLanguage = settings.captionLanguage)
                        }!!.clips.first { it.id == clip.id }
                    } catch (e: CancellationException) { throw e } catch (e: Throwable) {
                        if (e is ApiException && e.code == 401) throw e
                        // No speech / no audio track / transient AI error: render without captions rather than fail.
                        ProjectRepository.updateClip(projectId, clip.id) { it.copy(renderError = "Captions skipped: ${e.message}") }
                    } finally { audio.delete() }
                }

                // ---------- smart reframe ----------
                val (ow, oh) = ClipRenderer.outputSize(settings.aspect)
                val srcAspect = meta.displayWidth.toFloat() / meta.displayHeight.coerceAtLeast(1)
                val cropFrac = (ow.toFloat() / oh) / srcAspect
                val keys = if (settings.smartReframe && cropFrac < 0.95f) {
                    status(ProjectStatus.RENDERING, "$label · tracking faces", base + span * 0.2f)
                    runCatching { FaceTracker.track(source, clip.start, clip.end, cropFrac) }.getOrDefault(emptyList())
                } else emptyList()

                // ---------- render ----------
                val lang = clip.captionLanguage?.takeIf { it != "auto" } ?: p.detectedLanguage ?: "en"
                val words = clip.captions.flatMap { it.words }
                val punches = mutableListOf<Double>()
                words.filter { it.emphasis }.forEach { w -> if (punches.isEmpty() || w.start - punches.last() > 2.0) punches += w.start }
                val graphics = GraphicsSpec(clip.captions, clip.emojiMoments, clip.hook, clip.duration, settings, style, lang)
                val out = File(clipsDir, "${clip.id}.mp4")
                status(ProjectStatus.RENDERING, "$label · rendering", base + span * 0.3f)
                ClipRenderer.renderClip(
                    applicationContext, source, clip.start, clip.end, settings.aspect, keys, punches,
                    settings.zoomPunch, graphics, out,
                ) { prog ->
                    ProjectRepository.update(projectId) { it.copy(progress = base + span * (0.3f + 0.7f * prog), statusText = "$label · rendering ${(prog * 100).toInt()}%") }
                }
                ProjectRepository.updateClip(projectId, clip.id) { it.copy(renderStatus = "done", outputPath = out.absolutePath) }
            } catch (e: CancellationException) {
                ProjectRepository.updateClip(projectId, clip.id) { it.copy(renderStatus = "pending") }
                throw e
            } catch (e: Throwable) {
                // One bad clip must not kill the batch.
                ProjectRepository.updateClip(projectId, clip.id) { it.copy(renderStatus = "failed", renderError = e.message ?: e.toString()) }
                if (e is ApiException && e.code == 401) throw e
            }
        }
    }
}

/** Helper so UI code can stay free of @UnstableApi annotations. */
@androidx.annotation.OptIn(UnstableApi::class)
object Pipeline {
    fun start(context: Context, projectId: String) = ProcessingWorker.start(context, projectId)
    fun rerender(context: Context, projectId: String, clipId: String) = ProcessingWorker.start(context, projectId, clipId)
    fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork("process")
}
