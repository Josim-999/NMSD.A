package com.videostudio.app.work

import android.content.Context
import com.videostudio.app.App
import kotlin.concurrent.thread

/**
 * 3.36: YouTube videos posted through Buffer get their 5 languages (titles, descriptions, subtitles) as soon as they
 * show up on the channel. Checked when the app starts, when the connection comes back and by the watchdog; each video
 * is tried for up to two days, then dropped.
 */
object Languages {
    const val GIVE_UP_MS = 48L * 3600_000

    fun tickInBackground(context: Context) {
        val app = context.applicationContext as? App ?: return
        if (app.settings.languagesPending.isEmpty()) return
        thread(name = "languages-check") { runCatching { tick(context) } }
    }

    @Synchronized
    fun tick(context: Context): Int {
        val app = context.applicationContext as App
        var done = 0
        for (entry in app.settings.languagesPending) {
            val id = entry.substringBefore(':')
            val first = entry.substringAfter(':', "0").toLongOrNull() ?: 0L
            val p = app.store.get(id)
            val mark = p?.let { java.io.File(it.dir(app.store.root), "yt_languages.txt") }
            if (p == null || mark?.exists() == true || System.currentTimeMillis() - first > GIVE_UP_MS) { remove(app, id); continue }
            if (app.jobs.isRunning(id)) continue
            val pipeline = Pipeline(context, app.store, app.settings, log = {}, step = { _, _ -> }, cancelled = { false })
            runCatching { pipeline.addLanguagesToYouTube(p) }
            if (mark?.exists() == true) { remove(app, id); done++ }
        }
        return done
    }

    private fun remove(app: App, id: String) {
        app.settings.languagesPending = app.settings.languagesPending.filter { it.substringBefore(':') != id }
    }
}
