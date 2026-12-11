package com.videostudio.app

import com.videostudio.app.upload.BufferPacer
import com.videostudio.app.upload.BufferPost
import com.videostudio.app.work.BufferQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.49: Buffer handles 10-25 videos a day: timed hand-over, even spacing, nothing dropped, channels re-added. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V349Test {
    private val now = 1_800_000_000_000L
    private val day = 24 * 3600_000L

    @Test fun twentyFiveVideosADayAreSpreadAndNeverRefused() {
        var store = ""
        val pacer = BufferPacer({ store }, { store = it })
        val slots = (1..25).map { pacer.reserve("instagram", now) }
        assertEquals("the first goes now", now, slots.first())
        assertTrue("all 25 fit in one day on Instagram", slots.last() - now < day)
        assertTrue("evenly spaced, no burst", slots.zipWithNext().all { (a, b) -> b - a >= BufferPacer.rule("instagram").gapMs })
        // TikTok: 12 a day, the 13th takes the next day's first slot instead of being dropped.
        var t = ""
        val tik = BufferPacer({ t }, { t = it })
        val ts = (1..13).map { tik.reserve("tiktok", now) }
        assertTrue(ts.take(12).last() - now < day)
        assertTrue(ts.last() >= now + day)
        // A slot that could not be handed over is given back.
        val before = tik.nextAllowed("tiktok", now)
        val extra = tik.reserve("tiktok", now); tik.release("tiktok", extra)
        assertEquals(before, tik.nextAllowed("tiktok", now))
    }

    @Test fun bufferHoldsAFewTimedPostsAndOldestGoFirst() {
        val pending = listOf("check|a|ch1|p1|${now + 3600_000}|0", "check|b|ch1|p2|${now - 60_000}|0", "post|c|ch1|${now - 5000}|0|tiktok")
        assertEquals("only posts not yet due count", 1, BufferQueue.heldInBuffer(pending, "ch1", now))
        assertTrue(BufferQueue.olderWaiting(pending, "ch1", "d", now))
        assertFalse(BufferQueue.olderWaiting(pending, "ch1", "c", now - 5000))
        var store = ""
        val pacer = BufferPacer({ store }, { store = it })
        assertEquals(BufferQueue.SCHEDULE_AHEAD, BufferQueue.ahead(pacer, "ch1"))
        pacer.learnLimit("ch1", 3, now)
        assertEquals("Buffer's real limit is learned", 3, BufferQueue.ahead(pacer, "ch1"))
        assertTrue(BufferPacer.bufferBusy("You have reached the limit of scheduled posts on your plan"))
        assertTrue(BufferPacer.bufferBusy("Buffer's hourly limit is reached; try again in a few minutes."))
        assertFalse(BufferPacer.bufferBusy("Video is too long"))
    }

    @Test fun reAddedChannelsKeepTheirVideos() {
        val pending = listOf("post|a|old1|1|0|tiktok", "check|b|old1|p|1|0", "post|c|keep|2|0|facebook")
        val out = BufferQueue.remap(pending, mapOf("old1" to "new1"))
        assertEquals(listOf("post|a|new1|1|0|tiktok", "check|b|old1|p|1|0", "post|c|keep|2|0|facebook"), out)
    }

    @Test fun dueTimeIsInBuffersFormat() {
        assertTrue(BufferPost.isoTime(now).matches(Regex("""\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d([+-]\d\d:\d\d|Z)""")))
        val ch = BufferPost.Channel("c", "n", "tiktok", "profile")
        val input = BufferPost("k").postInput(ch, "asset", "hi", "t", true)
        assertEquals("shareNow", input.optString("mode"))
    }
}
