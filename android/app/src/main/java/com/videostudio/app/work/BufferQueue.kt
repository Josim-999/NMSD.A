package com.videostudio.app.work

import android.content.Context
import com.videostudio.app.App
import com.videostudio.app.upload.BufferPacer
import com.videostudio.app.upload.BufferPost
import kotlin.concurrent.thread

/**
 * 3.48: Buffer posts that wait their turn go out by themselves when their network's gap is over, and every post is
 * checked again a few minutes later (Buffer accepts a post first; the network may still refuse it). A refusal that
 * means "wait" (TikTok's 24-hour API block, spam check, a hiccup) is retried after that wait, up to three times; a
 * refusal only the owner can fix (Facebook "permissions… refresh your connection") is shown on the video.
 * Run when the app starts, when the connection comes back and by the watchdog.
 */
object BufferQueue {
    const val CHECK_AFTER_MS = 3 * 60_000L
    const val GIVE_UP_MS = 4L * 24 * 3600_000
    const val MAX_TRIES = 3

    fun tickInBackground(context: Context) {
        val app = context.applicationContext as? App ?: return
        if (app.settings.bufferPending.isEmpty()) return
        thread(name = "buffer-queue") { runCatching { tick(context) } }
    }

    @Synchronized
    fun tick(context: Context): Int {
        val app = context.applicationContext as App
        val s = app.settings
        if (s.bufferKey.isBlank()) return 0
        val pacer = BufferPacer({ s.bufferPacing }, { s.bufferPacing = it })
        val now = System.currentTimeMillis()
        var done = 0
        for (entry in s.bufferPending) {
            val f = entry.split("|")
            val p = f.getOrNull(1)?.let { app.store.get(it) }
            val channel = s.bufferChannels.firstOrNull { it.id == f.getOrNull(2) }
            if (p == null || channel == null) { drop(app, entry); continue }
            if (app.jobs.isRunning(p.id)) continue
            when (f[0]) {
                "post" -> {
                    val added = f.getOrNull(3)?.toLongOrNull() ?: now
                    if (now - added > GIVE_UP_MS) { drop(app, entry); continue }
                    if (!pacer.allowedNow(channel.service, now)) continue
                    val pipeline = Pipeline(context, app.store, app.settings, log = {}, step = { _, _ -> }, cancelled = { false })
                    val lines = runCatching { pipeline.postWithBuffer(p, onlyChannel = channel.id) }.getOrElse { listOf("${BufferPost.label(channel)}: ${it.message?.take(100)}") }
                    merge(app, p.id, lines)
                    done++
                }
                "check" -> {
                    val postId = f.getOrNull(3) ?: run { drop(app, entry); null } ?: continue
                    val at = f.getOrNull(4)?.toLongOrNull() ?: now
                    val tries = f.getOrNull(5)?.toIntOrNull() ?: 0
                    if (now - at < CHECK_AFTER_MS) continue
                    val st = BufferPost(s.bufferKey).status(postId)
                    when {
                        st == null -> if (now - at > 6 * 3600_000L) drop(app, entry)
                        st.first == "sent" -> drop(app, entry)
                        st.first == "error" -> {
                            drop(app, entry)
                            val err = st.second ?: "the network refused it"
                            val name = BufferPost.label(channel)
                            // Not uploaded after all: forget the upload so the status row shows it and it can go again.
                            val fresh = app.store.get(p.id) ?: p
                            fresh.uploads.removeAll { it.platform == channel.service && it.url == "buffer:$postId" }
                            app.store.save(fresh)
                            val line = if (BufferPacer.needsReconnect(err)) {
                                s.bufferNotice = "$name: open Buffer and reconnect this channel ($err)"
                                "$name: reconnect this channel in Buffer — ${err.take(110)}"
                            } else {
                                BufferPacer.waitFor(err)?.let { pacer.block(channel.service, it) }
                                if (tries + 1 < MAX_TRIES) {
                                    s.bufferPending = s.bufferPending + "post|${p.id}|${channel.id}|$now"
                                    "$name: waiting — ${err.take(110)} (tries again by itself)"
                                } else "$name: not uploaded — ${err.take(110)}"
                            }
                            merge(app, p.id, listOf(line))
                        }
                        now - at > 6 * 3600_000L -> drop(app, entry)
                    }
                }
                else -> drop(app, entry)
            }
        }
        return done
    }

    private fun drop(app: App, entry: String) { app.settings.bufferPending = app.settings.bufferPending.filter { it != entry } }

    /** Replaces this video's per-channel lines in its last upload result (what the status rows read). */
    internal fun mergeLines(last: String, lines: List<String>): String {
        val parts = last.split(" · ").map { it.trim() }.filter { it.isNotBlank() }.toMutableList()
        for (l in lines) {
            val key = l.substringBefore(":") + ":"
            val i = parts.indexOfFirst { it.startsWith(key) }
            if (i >= 0) parts[i] = l else parts += l
        }
        return parts.joinToString(" · ")
    }

    private fun merge(app: App, projectId: String, lines: List<String>) =
        app.settings.setLastAutoPost(projectId, mergeLines(app.settings.lastAutoPost(projectId), lines))
}
