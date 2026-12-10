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
        /** Conservative, well under each network's API limits (TikTok is the strictest). */
        val RULES = mapOf(
            "tiktok" to Rule(4 * H, 3),
            "instagram" to Rule(2 * H, 6),
            "facebook" to Rule(90 * 60_000L, 8),
            "youtube" to Rule(2 * H, 6),
        )
        val DEFAULT = Rule(2 * H, 6)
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

    fun record(service: String, at: Long = System.currentTimeMillis()) = write(lines() + "sent|$service|$at", at)

    fun block(service: String, forMs: Long, now: Long = System.currentTimeMillis()) = write(lines() + "block|$service|${now + forMs}", now)

    private fun write(all: List<String>, now: Long) {
        // Keep two days of history; older lines no longer matter.
        save(all.filter { l -> l.substringAfterLast("|").toLongOrNull()?.let { it > now - 48 * H } ?: false }.joinToString("\n"))
    }
}
