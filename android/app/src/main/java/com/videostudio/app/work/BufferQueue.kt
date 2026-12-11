package com.videostudio.app.work

import android.content.Context
import com.videostudio.app.App
import com.videostudio.app.upload.BufferPacer
import com.videostudio.app.upload.BufferPost
import kotlin.concurrent.thread

/**
 * 3.48: Buffer posts that wait their turn go out by themselves, and every post is checked again after it is due
 * (Buffer accepts a post first; the network may still refuse it).
 *
 * 3.49, owner: "10, 20, 25 videos a day, never face this again". Posts are handed to Buffer with an exact time
 * (Buffer publishes them, phone on or off), up to [SCHEDULE_AHEAD] per channel; the rest wait here, oldest first.
 * Nothing is dropped: when the owner removes and re-adds a channel (Buffer gives it a new id) its waiting videos move
 * to the new id; when nothing is connected they wait and a notice says what to do. A refusal that means "wait"
 * (TikTok's 24-hour block, spam check, Buffer's limits) never counts as a failure.
 * Run when the app starts, when the connection comes back and by the watchdog.
 */
object BufferQueue {
    const val CHECK_AFTER_MS = 3 * 60_000L
    /** A waiting post is kept this long at most (a month), so a long Buffer outage loses nothing. */
    const val GIVE_UP_MS = 30L * 24 * 3600_000
    const val MAX_TRIES = 3
    /** Real failures (not waits) before a post is given up. */
    const val MAX_FAILS = 5
    /** Timed posts kept inside Buffer per channel (the free plan allows 10 scheduled posts). */
    const val SCHEDULE_AHEAD = 8
    /** Projects handed over per run, so a big backlog stays well under Buffer's API limits. */
    const val PROJECTS_PER_TICK = 6

    /** The channel ids that were connected at the last check (null = not asked yet / could not ask). */
    @Volatile var lastLive: Set<String>? = null

    /** How many timed posts to keep in Buffer for [channelId]: [SCHEDULE_AHEAD], or less if Buffer said so. */
    fun ahead(pacer: BufferPacer, channelId: String) = minOf(SCHEDULE_AHEAD, pacer.limitFor(channelId) ?: SCHEDULE_AHEAD)

    /** Timed posts of [channelId] Buffer holds that are not due yet. */
    fun heldInBuffer(pending: List<String>, channelId: String, now: Long): Int = pending.count { e ->
        val f = e.split("|"); f.getOrNull(0) == "check" && f.getOrNull(2) == channelId && (f.getOrNull(4)?.toLongOrNull() ?: 0L) > now
    }

    /** True when another video has waited longer than [ownAdded] for [channelId]. */
    fun olderWaiting(pending: List<String>, channelId: String, projectId: String, ownAdded: Long): Boolean = pending.any { e ->
        val f = e.split("|"); f.getOrNull(0) == "post" && f.getOrNull(2) == channelId && f.getOrNull(1) != projectId && (f.getOrNull(3)?.toLongOrNull() ?: Long.MAX_VALUE) < ownAdded
    }

    /**
     * Moves waiting entries from channels that no longer exist to the connected channel of the same network
     * (Buffer gives a re-added channel a new id). Pure, so it is tested.
     */
    fun remap(pending: List<String>, gone: Map<String, String>): List<String> = pending.map { e ->
        val f = e.split("|").toMutableList()
        val to = f.getOrNull(2)?.let { gone[it] }
        if (f.getOrNull(0) == "post" && to != null) { f[2] = to; f.joinToString("|") } else e
    }

    /**
     * Reads Buffer's channels once and brings the app in line: new channels ticked, re-added channels take over the
     * old ones' videos, disconnected or missing channels shown as a notice. Returns the connected channel ids, or null
     * when Buffer could not be asked (then everything stays as it was).
     */
    fun syncChannels(s: com.videostudio.app.data.Settings, b: BufferPost, org: String, log: (String) -> Unit = {}): Set<String>? {
        val states = runCatching { b.channelStates(org) }.getOrNull() ?: return null
        if (states.isEmpty()) {
            s.bufferNotice = "Buffer: no channel is connected in your Buffer account. Open Buffer and connect TikTok, Instagram and Facebook; waiting videos post by themselves after that."
            lastLive = emptySet()
            return emptySet()
        }
        val live = states.filter { !it.second }.map { it.first }
        val ids = states.map { it.first.id }.toSet()
        val old = s.bufferChannels
        val known = s.bufferKnown.ifEmpty { old.map { it.id } }
        val added = states.map { it.first }.filter { it.id !in known }
        // A ticked channel that is gone, replaced by a connected channel of the same network.
        val gone = HashMap<String, String>()
        for (c in old) if (c.id !in ids && c.id in s.bufferChosen) live.firstOrNull { it.service == c.service }?.let { gone[c.id] = it.id }
        // Waiting videos whose channel is unknown now (e.g. after Check): the entry remembers its network.
        for (e in s.bufferPending) {
            val f = e.split("|"); val cid = f.getOrNull(2) ?: continue
            if (f.getOrNull(0) != "post" || cid in ids || cid in gone) continue
            val service = f.getOrNull(5) ?: old.firstOrNull { it.id == cid }?.service ?: continue
            live.firstOrNull { it.service == service }?.let { gone[cid] = it.id }
        }
        s.bufferChannels = states.map { it.first } + old.filter { it.id !in ids && it.id !in gone && it.id in s.bufferChosen }
        var chosen = s.bufferChosen.map { gone[it] ?: it } + added.map { it.id }
        chosen = chosen.distinct()
        s.bufferChosen = chosen
        if (gone.isNotEmpty()) { s.bufferPending = remap(s.bufferPending, gone); log("Buffer channel re-added: its waiting videos moved over.") }
        if (added.isNotEmpty()) log("New Buffer channel found and ticked: ${added.joinToString { BufferPost.label(it) }}.")
        s.bufferKnown = known + ids
        val off = states.filter { it.second && it.first.id in chosen }.map { it.first } +
            old.filter { it.id !in ids && it.id !in gone && it.id in chosen }
        s.bufferNotice = if (off.isNotEmpty()) "${BufferPost.label(off.first())}: open Buffer and reconnect this channel; its videos post by themselves after that."
            else if (s.bufferNotice.contains("reconnect") || s.bufferNotice.startsWith("Buffer: no channel")) "" else s.bufferNotice
        return live.map { it.id }.toSet().also { lastLive = it }
    }

    fun tickInBackground(context: Context) {
        val app = context.applicationContext as? App ?: return
        if (app.settings.bufferPending.isEmpty()) return
        thread(name = "buffer-queue") { runCatching { tick(context, force = true) } }
    }

    /** Background runs at most this often (the watchdog wakes every 3 min), to stay well inside Buffer's API limits. */
    const val MIN_TICK_GAP_MS = 10 * 60_000L
    @Volatile private var lastTick = 0L

    @Synchronized
    fun tick(context: Context, force: Boolean = false): Int {
        val app = context.applicationContext as App
        val s = app.settings
        if (s.bufferKey.isBlank() || s.bufferPending.isEmpty()) return 0
        if (!force && System.currentTimeMillis() - lastTick < MIN_TICK_GAP_MS) return 0
        lastTick = System.currentTimeMillis()
        val b = BufferPost(s.bufferKey)
        val org = s.bufferOrgId.ifBlank { runCatching { b.organizations().first().id }.getOrNull()?.also { s.bufferOrgId = it } ?: return 0 }
        val live = syncChannels(s, b, org) ?: return 0
        val pacer = BufferPacer({ s.bufferPacing }, { s.bufferPacing = it })
        val now = System.currentTimeMillis()
        var done = 0
        // 1) Re-check posts that are due.
        var checks = 0
        for (entry in s.bufferPending.filter { it.startsWith("check|") }) {
            val f = entry.split("|")
            val p = f.getOrNull(1)?.let { app.store.get(it) } ?: run { drop(app, entry); null } ?: continue
            val cid = f.getOrNull(2) ?: ""
            val postId = f.getOrNull(3) ?: run { drop(app, entry); null } ?: continue
            val dueAt = f.getOrNull(4)?.toLongOrNull() ?: now
            val tries = f.getOrNull(5)?.toIntOrNull() ?: 0
            if (now - dueAt < CHECK_AFTER_MS || checks >= 20) continue
            checks++
            val channel = s.bufferChannels.firstOrNull { it.id == cid }
            val service = channel?.service ?: p.uploads.firstOrNull { it.url == "buffer:$postId" }?.platform ?: ""
            val st = b.status(postId)
            val target = if (cid in live) cid else s.bufferChannels.firstOrNull { it.service == service && it.id in live }?.id
            fun again(line: String, counts: Boolean) {
                drop(app, entry)
                val fresh = app.store.get(p.id) ?: p
                fresh.uploads.removeAll { it.url == "buffer:$postId" }
                app.store.save(fresh)
                if (!counts || tries + 1 < MAX_TRIES) s.bufferPending = s.bufferPending + "post|${p.id}|${target ?: cid}|$now|0"
                merge(app, p.id, listOf(line))
            }
            val name = channel?.let { BufferPost.label(it) } ?: service
            when {
                st?.first == "sent" -> drop(app, entry)
                st?.first == "error" -> {
                    val err = st.second ?: "the network refused it"
                    when {
                        BufferPacer.needsReconnect(err) -> { s.bufferNotice = "$name: open Buffer and reconnect this channel ($err)"; again("$name: waiting — reconnect this channel in Buffer; it posts by itself after that", counts = false) }
                        BufferPacer.waitFor(err) != null -> { pacer.block(service, BufferPacer.waitFor(err)!!); again("$name: waiting — ${err.take(110)} (tries again by itself)", counts = false) }
                        tries + 1 < MAX_TRIES -> again("$name: waiting — ${err.take(110)} (tries again by itself)", counts = true)
                        else -> { drop(app, entry); val fresh = app.store.get(p.id) ?: p; fresh.uploads.removeAll { it.url == "buffer:$postId" }; app.store.save(fresh); merge(app, p.id, listOf("$name: not uploaded — ${err.take(110)}")) }
                    }
                }
                // The channel was removed from Buffer before its timed post went out: post it again on the new channel.
                st == null && cid !in live && now - dueAt > CHECK_AFTER_MS -> again("$name: waiting — channel changed in Buffer; posts again by itself", counts = false)
                now - dueAt > 12 * 3600_000L -> drop(app, entry)
            }
        }
        // 2) Hand waiting videos to Buffer, oldest first (postWithBuffer books slots and keeps the per-channel limit).
        val waiting = s.bufferPending.filter { it.startsWith("post|") }.map { it.split("|") }
        for (f in waiting) if (now - (f.getOrNull(3)?.toLongOrNull() ?: now) > GIVE_UP_MS) drop(app, f.joinToString("|"))
        val order = waiting.sortedBy { it.getOrNull(3)?.toLongOrNull() ?: now }.mapNotNull { it.getOrNull(1) }.distinct()
        for (pid in order) {
            if (done >= PROJECTS_PER_TICK) break
            val p = app.store.get(pid) ?: run { s.bufferPending = s.bufferPending.filter { !it.startsWith("post|$pid|") }; null } ?: continue
            if (app.jobs.isRunning(p.id)) continue
            val ready = s.bufferPending.filter { it.startsWith("post|$pid|") }.mapNotNull { it.split("|").getOrNull(2) }
                .any { (it == "any" && live.isNotEmpty() && s.bufferChannels.any { c -> c.id in s.bufferChosen }) || (it in live && heldInBuffer(s.bufferPending, it, now) < ahead(pacer, it)) }
            if (!ready) continue
            val pipeline = Pipeline(context, app.store, app.settings, log = {}, step = { _, _ -> }, cancelled = { false })
            val lines = runCatching { pipeline.postWithBuffer(p, null, synced = true) }.getOrElse { listOf("Buffer: ${it.message?.take(100)}") }
            merge(app, p.id, lines)
            done++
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
