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
    /**
     * 3.33: [waitFor] says why a job is parked ("net" = no connection, "quota" = free AIs used up, "voice" = no natural
     * voice answered, "retry" = anything else) and [notBefore] when it goes again by itself. [attempts] counts those
     * planned retries; [resumes] counts only the times Android killed the app mid-job.
     */
    data class Entry(val projectId: String, val kind: String, val extra: String, val since: Long, val resumes: Int,
                     val notBefore: Long = 0L, val attempts: Int = 0, val waitFor: String = "", val tried: Long = 0L)

    @Synchronized
    fun all(): List<Entry> = runCatching {
        val a = JSONArray(file.readText())
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Entry(it.getString("id"), it.getString("kind"), it.optString("extra"), it.optLong("since"), it.optInt("resumes"),
                it.optLong("notBefore"), it.optInt("attempts"), it.optString("waitFor"), it.optLong("tried"))
        }
    }.getOrDefault(emptyList())

    @Synchronized
    private fun write(list: List<Entry>) {
        val a = JSONArray()
        for (e in list) a.put(JSONObject().put("id", e.projectId).put("kind", e.kind).put("extra", e.extra).put("since", e.since).put("resumes", e.resumes)
            .put("notBefore", e.notBefore).put("attempts", e.attempts).put("waitFor", e.waitFor).put("tried", e.tried))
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
    /** 3.33: is the phone online? (tests replace it). Offline jobs wait and go on by themselves once it is. */
    @Volatile var online: () -> Boolean = { Net.online(context) }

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
        pending.put(PendingJobs.Entry(projectId, kind, extra, System.currentTimeMillis(), 0, tried = System.currentTimeMillis()))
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
                // 3.35: a one-tap video goes to the free cloud right away too, so it is made even if the phone goes offline.
                if (extra == AUTO) com.videostudio.app.cloud.FreeCloud.submitInBackground(context, projectId)
                pl.writeScript(p, extra.removePrefix(AUTO).removePrefix(FEEDBACK))
                // "auto": the one-tap New video path goes straight on to the finished video.
                if (extra == AUTO) {
                    val q = store.get(projectId)
                    // 3.33: only a draft without AI (every free AI used up, or offline) -> wait and write it again by
                    // itself; never stop at a draft the owner has to come back for.
                    if (q == null || q.scenes.isEmpty() || q.writer == Pipeline.BUILT_IN)
                        throw GeminiQuotaError("No AI could write a checked script yet; it is written again by itself.")
                    // The script is done: from here on a retry only makes the video (no second script, no extra AI calls).
                    pending.get(projectId)?.let { pending.put(it.copy(kind = KIND_RENDER, extra = "", attempts = 0, waitFor = "", notBefore = 0L)) }
                    com.videostudio.app.cloud.CloudMake.sendInBackground(context, settings, store, projectId) // 3.32: cloud copy too
                    pl.render(q)
                }
            }
            KIND_RENDER -> {
                // 3.53: a no-AI draft (every AI was busy) is never made into a video, so "Make the video" on it used to
                // fail again and again until the job gave up. Now the AI writes it first (the same locked script
                // engine, unchanged); if every AI is still busy it waits and tries again by itself.
                var q = p
                if (needsAiScript(q)) {
                    pl.writeScript(q, "")
                    q = store.get(projectId) ?: throw IllegalStateException("This video was deleted.")
                    if (needsAiScript(q)) throw GeminiQuotaError("No AI could write a checked script yet; it is written again by itself, then the video is made.")
                }
                // 3.32: the same video is also made on a free cloud phone; whichever finishes first wins.
                com.videostudio.app.cloud.CloudMake.sendInBackground(context, settings, store, projectId)
                com.videostudio.app.cloud.FreeCloud.submitInBackground(context, projectId) // 3.35: zero-setup free cloud
                pl.render(q)
            }
            KIND_UPLOAD -> if (extra == SCHEDULED) pl.uploadScheduled(p) else pl.uploadYouTube(p, extra.ifBlank { "public" })
            KIND_AUTOPOST -> pl.autoPostAll(p)
            KIND_DUBS -> pl.makeDubs(p) // 3.36: the voice in the 5 languages
            else -> throw IllegalStateException("Unknown job $kind")
        }
    }

    /**
     * 3.32: starts again every job that was cut off (the app was closed or killed while it ran). Called when the app
     * process starts, by the watchdog and by the sticky service. Returns how many were resumed.
     */
    fun resumePending(): Int = resumePending(force = false)

    /**
     * 3.33: [force] (the app came to the screen, or the connection came back) also starts jobs that are waiting for
     * a time, at most once every [FORCE_GAP_MS] each, so opening the app finishes what can be finished right now.
     * Offline, nothing starts: the jobs wait for the connection (a network-triggered Android job wakes the app).
     */
    @Synchronized
    fun resumePending(force: Boolean): Int {
        var n = 0
        val now = System.currentTimeMillis()
        val all = pending.all()
        if (all.isEmpty()) return 0
        val net = runCatching { online() }.getOrDefault(true)
        for (e in all) {
            if (isRunning(e.projectId)) continue
            val p = store.get(e.projectId)
            if (p == null || now - e.since > MAX_AGE_MS) {
                pending.remove(e.projectId)
                if (p != null) { p.error = "This job tried for a week without finishing; tap the button again to start it fresh."; store.save(p) }
                continue
            }
            // 3.53: the phone stopped the app MAX_RESUMES times in the middle of this job (battery saver, phone-maker
            // app killers, a call). It used to give up here ("tap the button again"); now it rests and goes on by
            // itself, like every other passing problem (3.32/3.33: a job finishes by itself).
            if (e.resumes >= MAX_RESUMES) {
                pending.put(e.copy(resumes = 0, waitFor = "rest", notBefore = now + REST_AFTER_KILLS_MS, tried = now))
                p.error = "Your phone stopped Video Studio ${e.resumes} times in the background. It goes on by itself at " +
                    "${BackgroundJob.localTime(now + REST_AFTER_KILLS_MS)} (your time), or right away when you open it. " +
                    "So it is not stopped again, allow background work (button below)."
                store.save(p)
                continue
            }
            if (!net) continue // waits for the connection; scheduled below
            val due = e.notBefore <= now || (force && (e.waitFor == "net" || now - e.tried >= FORCE_GAP_MS))
            if (!due) continue
            // A parked job going again on time is planned; one that was simply cut off was killed by Android.
            val killed = e.waitFor.isEmpty()
            pending.put(e.copy(resumes = if (killed) e.resumes + 1 else e.resumes, waitFor = "", notBefore = 0L, tried = now))
            start(e.projectId, e.kind, work(e.projectId, e.kind, e.extra), resumed = killed)
            n++
        }
        wakeLater()
        return n
    }

    /** 3.55: the card's "run it now": starts a parked job at once, at the owner's tap. False when offline or nothing is parked. */
    @Synchronized
    fun tryNow(projectId: String): Boolean {
        val e = pending.get(projectId) ?: return false
        if (isRunning(projectId) || store.get(projectId) == null || !runCatching { online() }.getOrDefault(true)) return false
        pending.put(e.copy(waitFor = "", notBefore = 0L, tried = System.currentTimeMillis()))
        start(projectId, e.kind, work(projectId, e.kind, e.extra), resumed = false)
        return true
    }

    /** Books the next wake-up: soon while anything runs, at the earliest waiting job otherwise, and on the connection. */
    fun wakeLater() {
        val left = pending.all()
        if (left.isEmpty()) return
        val now = System.currentTimeMillis()
        val next = if (anyRunning) BackgroundJob.WATCH_EVERY_MS
            else (left.minOf { it.notBefore } - now).coerceIn(60_000L, 15 * 60_000L)
        runCatching { BackgroundJob.scheduleWatch(context, next) }
        runCatching { BackgroundJob.scheduleOnline(context) }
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
                var msg = if (stopped) null else (t.message ?: t.toString())
                if (guard) runCatching { BackgroundJob.cancel(context, projectId, BackgroundJob.KIND_SCRIPT) }
                // 3.33, owner: "I only put the headline; it must finish by itself". A job that failed for a reason
                // that passes (offline, free AIs used up, no natural voice, a busy service) stays saved and goes
                // again by itself at the right moment, even with the app closed: never a dead end.
                val entry = pending.get(projectId)
                val retry = if (stopped || entry == null || store.get(projectId) == null) null else retryPlan(t, entry)
                if (retry == null) pending.remove(projectId) else {
                    pending.put(entry!!.copy(attempts = entry.attempts + 1, notBefore = retry.second, waitFor = retry.first, tried = System.currentTimeMillis()))
                    msg += when (retry.first) {
                        "net" -> " No internet right now: it goes on by itself as soon as the phone is online."
                        "quota" -> if (kind == KIND_SCRIPT) " Video Studio will write it again by itself at ${BackgroundJob.localTime(retry.second)} (your time), even if the app is closed."
                            else " It goes on by itself at ${BackgroundJob.localTime(retry.second)} (your time)."
                        "voice" -> " (Retry at ${BackgroundJob.localTime(retry.second)}, your time.)"
                        else -> " It tries again by itself at ${BackgroundJob.localTime(retry.second)} (your time)."
                    }
                }
                if (msg != null) store.get(projectId)?.let { p ->
                    p.error = msg
                    store.save(p)
                }
                edit(projectId) {
                    it.copy(
                        step = if (stopped) "Stopped" else if (retry != null) "Waiting: goes on by itself" else "Failed",
                        progress = null,
                        log = it.log + (if (msg != null) "Error: $msg" else "Stopped."),
                        running = false,
                        error = msg,
                        cancelRequested = false,
                    )
                }
                if (retry != null) wakeLater() else if (msg != null) finishedNote(projectId, kind, msg)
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

    /**
     * 3.33: when a failed job goes again (why, at what time), or null when it really cannot finish (the owner
     * stopped it, the video was deleted, or the same unexplained error came back [MAX_ATTEMPTS] times).
     */
    private fun retryPlan(t: Throwable, e: PendingJobs.Entry): Pair<String, Long>? {
        val now = System.currentTimeMillis()
        val n = e.attempts
        if (t.message?.contains("was deleted") == true) return null
        return when {
            !runCatching { online() }.getOrDefault(true) || Net.isNetworkError(t) -> "net" to now + 30_000L
            // 3.40: only busy for a minute -> try again in ~2-3 min, not the long daily-quota wait.
            t is GeminiQuotaError && t.perMinute -> "busy" to now + (2 + n.coerceAtMost(2)) * 60_000L
            t is GeminiQuotaError -> "quota" to now + QUOTA_WAIT_MIN[n.coerceAtMost(QUOTA_WAIT_MIN.lastIndex)] * 60_000L
            t is com.videostudio.app.voice.NoNaturalVoice -> "voice" to now + 5 * 60_000L * (1L shl n.coerceAtMost(4))
            n >= MAX_ATTEMPTS -> null
            else -> "retry" to now + RETRY_WAIT_MIN[n.coerceAtMost(RETRY_WAIT_MIN.lastIndex)] * 60_000L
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
        const val KIND_DUBS = "dubs"
        const val AUTO = "auto"
        const val FEEDBACK = "fb:"
        const val SCHEDULED = "scheduled"
        /** Times Android may kill the app in the middle of the same job before the owner is asked (3.33: was 8). */
        const val MAX_RESUMES = 25
        /** 3.33: a job keeps trying for a week (was 36 hours): free AI quotas reset daily. */
        const val MAX_AGE_MS = 7 * 24 * 60 * 60 * 1000L
        /** 3.53: after MAX_RESUMES kills the job rests this long, then goes on by itself (it no longer gives up). */
        const val REST_AFTER_KILLS_MS = 20 * 60_000L

        /** 3.53: a script that must still be written by an AI before any video is made from it. */
        fun needsAiScript(p: com.videostudio.app.data.Project): Boolean =
            p.scenes.isEmpty() || p.writer == com.videostudio.app.work.Pipeline.BUILT_IN
        /** Unexplained errors: tries again after 2, 5, 15, 30, then every 60 minutes, this many times. */
        const val MAX_ATTEMPTS = 12
        val RETRY_WAIT_MIN = longArrayOf(2, 5, 15, 30, 60)
        /** Free AIs used up: other free AIs come back within minutes or hours, so try again every 10-60 minutes. */
        val QUOTA_WAIT_MIN = longArrayOf(10, 20, 40, 60)
        const val FORCE_GAP_MS = 2 * 60_000L
    }
}

/** 3.33: is there internet, and did a job fail only because there was none? */
object Net {
    fun online(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        val n = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(n) ?: return true
        caps.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(true)

    fun isNetworkError(t: Throwable): Boolean {
        var x: Throwable? = t
        var depth = 0
        while (x != null && depth++ < 8) {
            if (x is java.net.UnknownHostException || x is java.net.ConnectException || x is java.net.NoRouteToHostException ||
                x is java.net.SocketTimeoutException || x is java.io.InterruptedIOException) return true
            val m = x.message.orEmpty()
            if (m.contains("Unable to resolve host") || m.contains("Failed to connect") || m.contains("No address associated")) return true
            x = x.cause
        }
        return false
    }
}

/** 3.32: asks once (Android's own one-tap dialog) to let Video Studio keep working in the background. */
object BatteryHelp {
    fun exempt(context: Context): Boolean =
        runCatching { context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName) }.getOrDefault(false)

    fun askOnce(context: Context, settings: Settings) {
        if (!com.videostudio.app.App.visible || settings.askedBattery || exempt(context)) return
        settings.askedBattery = true
        ask(context)
    }

    /** 3.55: Android's own "allow background work" question; nothing when it is allowed already. */
    fun ask(context: Context) {
        if (exempt(context)) return
        runCatching {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:" + context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
