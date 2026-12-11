package com.videostudio.app.upload

/**
 * 3.48: posts are spaced out per network. Buffer's history (7 Dec) showed ~40 posts sent in 12 minutes: TikTok then
 * blocked the channel for 24 h ("a large number of posts published through the API") and flagged one as spam, and
 * Facebook started refusing Reels. Each network now gets a minimum gap and a daily cap; a network that says "wait"
 * is left alone exactly that long. Pure logic over a saved text, so it is testable and survives restarts.
 */
class BufferPacer(private val load: () -> String, private val save: (String) -> Unit) {
    data class Rule(val gapMs: Long, val perDay: Int)

    companion object {
        private const val H = 3600_000L
        /**
         * 3.49, owner: "some days I upload 10, 20, 25 videos": daily caps sized for that, every post spread evenly
         * through the day (bursts are what TikTok flagged: ~40 in 12 minutes). Each stays under the network's own API
         * limit (Instagram 50/24 h, TikTok's per-creator cap ~15/24 h, Facebook Pages and YouTube Shorts higher).
         * Videos over a cap are never dropped: they take the next free slot (the next day).
         */
        val RULES = mapOf(
            "tiktok" to Rule(75 * 60_000L, 12),
            "instagram" to Rule(45 * 60_000L, 25),
            "facebook" to Rule(40 * 60_000L, 25),
            "youtube" to Rule(60 * 60_000L, 15),
        )
        val DEFAULT = Rule(60 * 60_000L, 12)
        fun rule(service: String) = RULES[service] ?: DEFAULT

        /** How long a network's own refusal means "stop for now" (null = not a pacing problem). */
        fun waitFor(error: String): Long? {
            val e = error.lowercase()
            return when {
                "24 hours" in e || "large number of posts" in e -> 24 * H
                "spam" in e -> 12 * H
                "rate limit" in e || "too many" in e -> 6 * H
                "having some troubles" in e || "try again later" in e || "temporarily" in e -> 1 * H
                else -> null
            }
        }

        /** 3.49: Buffer's own plan limit (free plan: 10 scheduled posts) or API rate limit: hold the post on the phone a while. */
        fun bufferBusy(error: String): Boolean {
            val e = error.lowercase()
            return ("limit" in e && ("scheduled" in e || "plan" in e || "upgrade" in e || "queue" in e)) || "hourly limit" in e || "429" in e
        }

        /** A refusal only the owner can fix (reconnect the channel in Buffer). */
        fun needsReconnect(error: String): Boolean {
            val e = error.lowercase()
            return "permission" in e || "refresh your connection" in e || "reconnect" in e || "disconnected" in e || "expired" in e
        }
    }

    // Saved as lines: "sent|service|epoch" and "block|service|epoch-until".
    private fun lines() = load().lines().filter { it.isNotBlank() }

    fun sentTimes(service: String): List<Long> = lines().mapNotNull { l ->
        val p = l.split("|"); if (p.size == 3 && p[0] == "sent" && p[1] == service) p[2].toLongOrNull() else null
    }

    fun blockedUntil(service: String): Long = lines().mapNotNull { l ->
        val p = l.split("|"); if (p.size == 3 && p[0] == "block" && p[1] == service) p[2].toLongOrNull() else null
    }.maxOrNull() ?: 0L

    /** The earliest time a new post may go to [service]. */
    fun nextAllowed(service: String, now: Long = System.currentTimeMillis()): Long {
        val r = rule(service)
        val sent = sentTimes(service).sorted()
        var t = maxOf(now, blockedUntil(service))
        sent.lastOrNull()?.let { t = maxOf(t, it + r.gapMs) }
        // Daily cap over a rolling 24 hours: wait until the oldest of the last [perDay] posts is a day old.
        val recent = sent.filter { it > t - 24 * H }
        if (recent.size >= r.perDay) t = maxOf(t, recent[recent.size - r.perDay] + 24 * H)
        return t
    }

    fun allowedNow(service: String, now: Long = System.currentTimeMillis()) = nextAllowed(service, now) <= now + 60_000

    /**
     * 3.49: books the next free slot for [service] (now, or later today/tomorrow) and returns it. Buffer is then told
     * to publish at exactly that time, so posts keep going out on schedule even while the phone is off.
     */
    fun reserve(service: String, now: Long = System.currentTimeMillis()): Long {
        val at = nextAllowed(service, now)
        record(service, at)
        return at
    }

    /** 3.49: how many timed posts Buffer really lets [channelId] hold, learned from its own "limit" refusal (a day). */
    fun limitFor(channelId: String): Int? = lines().mapNotNull { l ->
        val p = l.split("|"); if (p.size == 4 && p[0] == "limit" && p[1] == channelId) p[2].toIntOrNull() else null
    }.lastOrNull()

    fun learnLimit(channelId: String, n: Int, now: Long = System.currentTimeMillis()) =
        write(lines().filter { !it.startsWith("limit|$channelId|") } + "limit|$channelId|${maxOf(1, n)}|$now", now)

    /** 3.49: gives a booked slot back (the post could not be handed to Buffer). */
    fun release(service: String, at: Long) = write(lines().filter { it != "sent|$service|$at" }, System.currentTimeMillis())

    fun record(service: String, at: Long = System.currentTimeMillis()) = write(lines() + "sent|$service|$at", minOf(at, System.currentTimeMillis()))

    fun block(service: String, forMs: Long, now: Long = System.currentTimeMillis()) = write(lines() + "block|$service|${now + forMs}", now)

    private fun write(all: List<String>, now: Long) {
        // Keep two days of history; older lines no longer matter.
        save(all.filter { l -> l.substringAfterLast("|").toLongOrNull()?.let { it > now - 48 * H } ?: false }.joinToString("\n"))
    }
}
