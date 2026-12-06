package com.videostudio.app.work

import android.content.Context
import android.content.Intent
import com.videostudio.app.ai.GeminiQuotaError
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class JobState(
    val projectId: String,
    val kind: String,
    val step: String = "Starting",
    val progress: Float? = null,
    val log: List<String> = emptyList(),
    val running: Boolean = true,
    val error: String? = null,
    val cancelRequested: Boolean = false,
)

/**
 * 3.32 (owner: "once I start a video it must finish by itself, even if I minimise or close the app"):
 * every job started with [Jobs.run] is written to disk the moment it starts and removed only when it ends.
 * If Android stops the app (swiped away, battery saver, low memory, phone-maker task killers, the Android 15
 * 6-hour limit), the job is still on disk, and it is started again by itself:
 * - when the app process starts for any reason (App.onCreate): opening the app, the sticky service coming back,
 *   or the watchdog below;
 * - by the watchdog, a JobScheduler job that Android runs every few minutes while a job is unfinished, even when
 *   the app is closed and after a phone restart.
 */
class PendingJobs(private val file: File) {
    data class Entry(val projectId: String, val kind: String, val extra: String, val since: Long, val resumes: Int)

    @Synchronized
    fun all(): List<Entry> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Entry(it.getString("id"), it.getString("kind"), it.optString("extra"), it.optLong("since"), it.optInt("resumes"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun write(list: List<Entry>) {
        val a = JSONArray()
        for (e in list) a.put(JSONObject().put("id", e.projectId).put("kind", e.kind).put("extra", e.extra).put("since", e.since).put("resumes", e.resumes))
        file.parentFile?.mkdirs()
        val tmp = File(file.path + ".tmp")
        tmp.writeText(a.toString())
        if (!tmp.renameTo(file)) { file.writeText(a.toString()); tmp.delete() }
    }

    @Synchronized
    fun put(e: Entry) = write(all().filter { it.projectId != e.projectId } + e)

    @Synchronized
    fun remove(projectId: String) = write(all().filter { it.projectId != projectId })

    fun get(projectId: String) = all().firstOrNull { it.projectId == projectId }
}

/** Long work (script, render, upload) runs here, one job per video, kept alive by [JobService]. */
class Jobs(
    private val context: Context,
    private val store: ProjectStore,
    private val settings: Settings,
    /** Tests only: replaces what a kind of job does. */
    private val factory: ((String, String, String) -> (Pipeline) -> Unit)? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow<Map<String, JobState>>(emptyMap())
    val state: StateFlow<Map<String, JobState>> = _state
    val pending = PendingJobs(File(context.filesDir, "pending_jobs.json"))

    val anyRunning: Boolean get() = _state.value.values.any { it.running }

    fun isRunning(id: String) = _state.value[id]?.running == true

    private fun edit(id: String, f: (JobState) -> JobState) = _state.update { m ->
        val j = m[id] ?: return@update m
        m + (id to f(j))
    }

    fun cancel(id: String) {
        pending.remove(id) // a stopped job is never resumed
        edit(id) { it.copy(step = "Stopping…", cancelRequested = true) }
    }

    fun clear(id: String) = _state.update { m -> if (m[id]?.running == true) m else m - id }

    /**
     * 3.32: starts a job that survives the app being closed or killed. [kind] is one of script / render / upload /
     * autopost; [extra] is what the job needs to be done again from scratch (see [work]); [live] optionally replaces
     * the work for this first run (the resume always uses [work]).
     */
    fun run(projectId: String, kind: String, extra: String = "", live: ((Pipeline) -> Unit)? = null) {
        if (isRunning(projectId)) return
        pending.put(PendingJobs.Entry(projectId, kind, extra, System.currentTimeMillis(), pending.get(projectId)?.takeIf { it.kind == kind }?.resumes ?: 0))
        runCatching { BackgroundJob.scheduleWatch(context) }
        BatteryHelp.askOnce(context, settings)
        // [live]: what the screen asked for this time; a resume after a kill rebuilds the same job from [work].
        start(projectId, kind, live ?: work(projectId, kind, extra), false)
    }

    /** What each kind of job does, rebuilt from the saved record so it can be done again after a kill. */
    fun work(projectId: String, kind: String, extra: String): (Pipeline) -> Unit = factory?.invoke(projectId, kind, extra) ?: { pl ->
        val p = store.get(projectId) ?: throw IllegalStateException("This video was deleted.")
        when (kind) {
            KIND_SCRIPT -> {
                pl.writeScript(p, extra.removePrefix(AUTO).removePrefix(FEEDBACK))
                // "auto": the one-tap New video path goes straight on to the finished video.
                if (extra == AUTO) store.get(projectId)?.takeIf { it.scenes.isNotEmpty() && it.writer != Pipeline.BUILT_IN }?.let {
                    com.videostudio.app.cloud.CloudMake.sendInBackground(context, settings, store, projectId) // 3.32: cloud copy too
                    pl.render(it)
                }
            }
            KIND_RENDER -> {
                // 3.32: the same video is also made on a free cloud phone; whichever finishes first wins.
                com.videostudio.app.cloud.CloudMake.sendInBackground(context, settings, store, projectId)
                pl.render(p)
            }
            KIND_UPLOAD -> if (extra == SCHEDULED) pl.uploadScheduled(p) else pl.uploadYouTube(p, extra.ifBlank { "public" })
            KIND_AUTOPOST -> pl.autoPostAll(p)
            else -> throw IllegalStateException("Unknown job $kind")
        }
    }

    /**
     * 3.32: starts again every job that was cut off (the app was closed or killed while it ran). Called when the app
     * process starts, by the watchdog and by the sticky service. Returns how many were resumed.
     */
    fun resumePending(): Int {
        var n = 0
        val now = System.currentTimeMillis()
        for (e in pending.all()) {
            if (isRunning(e.projectId)) continue
            val p = store.get(e.projectId)
            if (p == null || now - e.since > MAX_AGE_MS || e.resumes >= MAX_RESUMES) {
                pending.remove(e.projectId)
                if (p != null) { p.error = "Android stopped this job ${e.resumes} times; tap the button again to finish it."; store.save(p) }
                continue
            }
            pending.put(e.copy(resumes = e.resumes + 1))
            start(e.projectId, e.kind, work(e.projectId, e.kind, e.extra), resumed = true)
            n++
        }
        if (n > 0) runCatching { BackgroundJob.scheduleWatch(context) }
        return n
    }

    fun start(projectId: String, kind: String, resumed: Boolean = false, work: (Pipeline) -> Unit) = start(projectId, kind, work, resumed)

    private fun start(projectId: String, kind: String, work: (Pipeline) -> Unit, resumed: Boolean) {
        if (isRunning(projectId)) return
        val first = if (resumed) listOf("Resumed by itself: Android had stopped the app, so the job starts again here.") else emptyList()
        _state.update { it + (projectId to JobState(projectId, kind, step = if (resumed) "Resuming" else "Starting", log = first)) }
        startService()
        // 3.19: a new script always finishes, even if the app is swiped away or killed (see BackgroundJob.scheduleResume).
        val guard = kind == "script" && store.get(projectId)?.status != com.videostudio.app.data.Status.SCRIPTED
        if (guard) runCatching { BackgroundJob.scheduleResume(context, projectId) }
        scope.launch {
            val pipeline = Pipeline(
                context, store, settings,
                log = { line -> edit(projectId) { it.copy(log = (it.log + line).takeLast(200)) } },
                step = { s, p -> edit(projectId) { it.copy(step = s, progress = p) } },
                cancelled = { _state.value[projectId]?.cancelRequested == true },
            )
            try {
                work(pipeline)
                val stopped = _state.value[projectId]?.cancelRequested == true
                pending.remove(projectId)
                if (guard) runCatching { BackgroundJob.cancel(context, projectId, BackgroundJob.KIND_SCRIPT) }
                edit(projectId) { it.copy(step = if (stopped) "Stopped" else "Done", progress = null, running = false, cancelRequested = false) }
                if (!stopped) finishedNote(projectId, kind, null)
            } catch (t: Throwable) {
                val stopped = _state.value[projectId]?.cancelRequested == true
                pending.remove(projectId)
                var msg = if (stopped) null else (t.message ?: t.toString())
                if (guard) runCatching { BackgroundJob.cancel(context, projectId, BackgroundJob.KIND_SCRIPT) }
                // Never stuck: when every free model is used up, the script is written again by itself after the reset.
                if (!stopped && t is com.videostudio.app.voice.NoNaturalVoice) {
                    val at = BackgroundJob.scheduleVideo(context, projectId)
                    msg += " (Retry at ${BackgroundJob.localTime(at)}, your time.)"
                }
                if (!stopped && t is GeminiQuotaError && kind == "script") {
                    val at = BackgroundJob.scheduleScript(context, projectId)
                    msg += " Video Studio will write it again by itself at ${BackgroundJob.localTime(at)} (your time), even if the app is closed."
                }
                if (msg != null) store.get(projectId)?.let { p ->
                    p.error = msg
                    store.save(p)
                }
                edit(projectId) {
                    it.copy(
                        step = if (stopped) "Stopped" else "Failed",
                        progress = null,
                        log = it.log + (if (msg != null) "Error: $msg" else "Stopped."),
                        running = false,
                        error = msg,
                        cancelRequested = false,
                    )
                }
                if (msg != null) finishedNote(projectId, kind, msg)
            }
        }
    }

    /** 3.32: a notification when a job ends while the app is not on screen, so the owner knows it is done. */
    private fun finishedNote(projectId: String, kind: String, error: String?) {
        if (com.videostudio.app.App.visible) return
        val title = store.get(projectId)?.displayTitle().orEmpty()
        val what = when (kind) { KIND_SCRIPT -> "Script"; KIND_RENDER -> "Video"; KIND_AUTOPOST, KIND_UPLOAD -> "Upload"; else -> "Job" }
        runCatching {
            if (error == null) BackgroundJob.notify(context, projectId, "$what ready: $title", "Finished in the background. Tap to open.")
            else BackgroundJob.notify(context, projectId, "$what could not finish: $title", error.take(200))
        }
    }

    private fun startService() {
        runCatching { context.startForegroundService(Intent(context, JobService::class.java)) }
    }

    companion object {
        const val KIND_SCRIPT = "script"
        const val KIND_RENDER = "render"
        const val KIND_UPLOAD = "upload"
        const val KIND_AUTOPOST = "autopost"
        const val AUTO = "auto"
        const val FEEDBACK = "fb:"
        const val SCHEDULED = "scheduled"
        const val MAX_RESUMES = 8
        const val MAX_AGE_MS = 36 * 60 * 60 * 1000L
    }
}

/** 3.32: asks once (Android's own one-tap dialog) to let Video Studio keep working in the background. */
object BatteryHelp {
    fun exempt(context: Context): Boolean =
        runCatching { context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)

    fun askOnce(context: Context, settings: Settings) {
        if (!com.videostudio.app.App.visible || settings.askedBattery || exempt(context)) return
        settings.askedBattery = true
        runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
