package com.videostudio.app.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.PersistableBundle
import androidx.core.app.NotificationCompat
import com.videostudio.app.App
import com.videostudio.app.MainActivity
import com.videostudio.app.ai.Gemini
import com.videostudio.app.ai.GeminiQuotaError
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.concurrent.thread

/**
 * Work Android runs for us even when the app is closed:
 * - "script": writes a script again after Gemini's free quotas reset (midnight Pacific time);
 * - "upload": uploads a scheduled video to YouTube as soon as the phone is online.
 * Jobs survive a restart of the phone.
 */
class BackgroundJob : android.app.job.JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val kind = params.extras.getString(EXTRA_KIND) ?: return false
        if (kind == KIND_WATCH || kind == KIND_ONLINE) return watch(params, online = kind == KIND_ONLINE)
        val id = params.extras.getString(EXTRA_PROJECT) ?: return false
        val tries = params.extras.getInt(EXTRA_TRIES, 0)
        val app = application as App
        // 3.33: a job saved by Jobs.run is finished by Jobs itself (the whole chain to the video), never half here.
        if (kind != KIND_UPLOAD && app.jobs.pending.get(id) != null) return watch(params, online = true)
        thread(name = "background-$kind") {
            val p = app.store.get(id)
            var reschedule = false
            if (p != null) {
                val lines = ArrayList<String>()
                val pipeline = Pipeline(this, app.store, app.settings, log = { lines.add(it) }, step = { _, _ -> }, cancelled = { false })
                try {
                    when (kind) {
                        KIND_SCRIPT -> {
                            // 3.19 resume guard: the in-app job is still writing (app open) -> check again later;
                            // already finished -> nothing to do; otherwise the app was closed mid-script, so finish it here.
                            if (app.jobs.isRunning(id)) { scheduleResume(this, id); jobFinished(params, false); return@thread }
                            if (p.status == com.videostudio.app.data.Status.SCRIPTED && p.scenes.isNotEmpty() && p.error.isBlank()) { jobFinished(params, false); return@thread }
                            notify(this, id, "Finishing your script: ${p.displayTitle()}", "The app was closed, so Video Studio is writing it in the background.")
                            pipeline.writeScript(p)
                            notify(this, id, "Script ready: ${p.displayTitle()}", "Open it to make the video.")
                        }
                        KIND_VIDEO -> {
                            // 3.21: no natural voice could be reached last time; record and make the video now.
                            if (app.jobs.isRunning(id)) { jobFinished(params, false); return@thread }
                            pipeline.render(p)
                            notify(this, id, "Video ready: ${p.displayTitle()}", "Recorded with a natural voice.")
                        }
                        KIND_UPLOAD -> {
                            pipeline.uploadScheduled(p)
                            notify(this, id, "Scheduled on YouTube: ${p.displayTitle()}", "It goes public at the time you chose.")
                        }
                    }
                } catch (e: GeminiQuotaError) {
                    reschedule = tries < 3
                } catch (e: com.videostudio.app.voice.NoNaturalVoice) {
                    reschedule = tries < 6
                } catch (e: Exception) {
                    // A network drop during an upload: try again later (Android waits for a connection).
                    reschedule = kind == KIND_UPLOAD && tries < 5
                    if (!reschedule) notify(this, id, "Could not finish: ${p.displayTitle()}", e.message ?: e.toString())
                }
            }
            if (reschedule && p != null) {
                when (kind) {
                    KIND_SCRIPT -> scheduleScript(this, id, tries + 1)
                    KIND_VIDEO -> scheduleVideo(this, id, tries + 1)
                    else -> scheduleUpload(this, id, tries + 1)
                }
            }
            jobFinished(params, false)
        }
        return true
    }

    /**
     * 3.32 watchdog: runs every few minutes while any job is unfinished, even when the app is closed (and after a
     * phone restart). Waking the app already resumes cut-off jobs (App.onCreate); this keeps the app awake while they
     * run and books the next check, so a job Android kills again is picked up again within minutes.
     */
    private fun watch(params: JobParameters, online: Boolean = false): Boolean {
        val app = application as App
        // The connection is back (or a planned retry time came): go on with everything that waits.
        app.jobs.resumePending(force = online)
        val cloud = app.settings.cloudJobs.isNotEmpty() || com.videostudio.app.cloud.FreeCloud.active(app)
        val langs = app.settings.languagesPending.isNotEmpty() // 3.36
        val posts = app.settings.bufferPending.isNotEmpty() // 3.48: Buffer posts waiting their turn or a re-check
        if (app.jobs.pending.all().isEmpty() && !app.jobs.anyRunning && !cloud && !langs && !posts) return false
        // The next check is booked first, in case this process dies (at the earliest waiting job, and on the connection).
        if (app.jobs.pending.all().isNotEmpty()) app.jobs.wakeLater() else scheduleWatch(this, WATCH_EVERY_MS)
        thread(name = "watchdog") {
            // 3.32: videos finished on the free cloud phone come home by themselves, even with the app closed.
            if (cloud) runCatching { com.videostudio.app.cloud.CloudMake.collect(this) }
            // 3.35: the zero-setup free cloud: send what waited for the connection, bring finished videos home.
            if (cloud) runCatching { com.videostudio.app.cloud.FreeCloud.tick(this) }
            // 3.36: YouTube videos posted through Buffer get their 5 languages once they are on the channel.
            if (langs) runCatching { Languages.tick(this) }
            if (posts) runCatching { BufferQueue.tick(this) }
            val until = System.currentTimeMillis() + 9 * 60_000L // regular jobs get about 10 minutes
            while (app.jobs.anyRunning && System.currentTimeMillis() < until) Thread.sleep(5_000)
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true

    companion object {
        const val EXTRA_PROJECT = "project"
        const val EXTRA_KIND = "kind"
        const val EXTRA_TRIES = "tries"
        const val KIND_SCRIPT = "script"
        const val KIND_UPLOAD = "upload"
        const val KIND_VIDEO = "video"
        const val KIND_WATCH = "watch"
        /** 3.33: runs the moment the phone is online again (Android waits for the connection, even with the app closed). */
        const val KIND_ONLINE = "online"
        private const val ONLINE_ID = 0x3fff_fff2
        const val WATCH_EVERY_MS = 3 * 60_000L
        private const val WATCH_ID = 0x3fff_fff1
        private const val CHANNEL = "background"

        private fun jobId(id: String, kind: String) = (kind + id).hashCode() and 0x3fffffff

        private fun schedule(context: Context, id: String, kind: String, tries: Int, delayMs: Long) {
            val extras = PersistableBundle().apply {
                putString(EXTRA_PROJECT, id); putString(EXTRA_KIND, kind); putInt(EXTRA_TRIES, tries)
            }
            val info = JobInfo.Builder(jobId(id, kind), ComponentName(context, BackgroundJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(delayMs.coerceAtLeast(0))
                .setPersisted(true)
                .setExtras(extras)
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(info)
        }

        /** 3.32: books the watchdog (see [watch]); runs once there is a connection, survives a phone restart. */
        fun scheduleWatch(context: Context, delayMs: Long = 60_000L) {
            val info = JobInfo.Builder(WATCH_ID, ComponentName(context, BackgroundJob::class.java))
                .setMinimumLatency(delayMs)
                .setOverrideDeadline(delayMs + 2 * 60_000L)
                .setPersisted(true)
                .setExtras(PersistableBundle().apply { putString(EXTRA_KIND, KIND_WATCH) })
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(info)
        }

        /** 3.33: wakes the app as soon as there is a connection, so offline jobs go on by themselves. */
        fun scheduleOnline(context: Context) {
            val info = JobInfo.Builder(ONLINE_ID, ComponentName(context, BackgroundJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setMinimumLatency(15_000L)
                .setPersisted(true)
                .setExtras(PersistableBundle().apply { putString(EXTRA_KIND, KIND_ONLINE) })
                .build()
            context.getSystemService(JobScheduler::class.java).schedule(info)
        }

        /** Writes the script again a few minutes after the free quotas reset. Returns when, for the message. */
        fun scheduleScript(context: Context, id: String, tries: Int = 0): Long {
            // First retry soon (per-minute limits and resting services clear in minutes), later ones after the daily reset.
            val at = if (tries == 0) System.currentTimeMillis() + 20 * 60_000L else Gemini.nextReset() + 5 * 60_000L
            schedule(context, id, KIND_SCRIPT, tries, at - System.currentTimeMillis())
            return at
        }

        /**
         * 3.19: started with every new script. If the app is closed or killed mid-script, Android runs this about
         * 90 s later and finishes the script with the same rules; the in-app job cancels it when it ends.
         */
        fun scheduleResume(context: Context, id: String) = schedule(context, id, KIND_SCRIPT, 0, RESUME_AFTER_MS)
        const val RESUME_AFTER_MS = 90_000L

        /** 3.21: makes the video again (natural voice) after 5, 10, 20... minutes, once there is a connection. */
        fun scheduleVideo(context: Context, id: String, tries: Int = 0): Long {
            val wait = 5 * 60_000L * (1L shl tries.coerceAtMost(4))
            schedule(context, id, KIND_VIDEO, tries, wait)
            return System.currentTimeMillis() + wait
        }

        /** Uploads as soon as there is a connection (after a back-off when it is a retry). */
        fun scheduleUpload(context: Context, id: String, tries: Int = 0) =
            schedule(context, id, KIND_UPLOAD, tries, if (tries == 0) 0 else 60_000L * tries * tries)

        fun cancel(context: Context, id: String, kind: String) =
            context.getSystemService(JobScheduler::class.java).cancel(jobId(id, kind))

        fun isScheduled(context: Context, id: String, kind: String) =
            context.getSystemService(JobScheduler::class.java).getPendingJob(jobId(id, kind)) != null

        fun localTime(ms: Long): String =
            DateTimeFormatter.ofPattern("EEE h:mm a").format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

        fun notify(context: Context, id: String, title: String, text: String) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Finished in the background", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(
                context, id.hashCode(), Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            runCatching {
                nm.notify(
                    jobId(id, title).let { it }, NotificationCompat.Builder(context, CHANNEL)
                        .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                        .setContentTitle(title).setContentText(text)
                        .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                        .setContentIntent(open).setAutoCancel(true).build()
                )
            }
        }
    }
}
