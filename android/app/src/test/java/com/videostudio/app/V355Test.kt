package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.GeminiQuotaError
import com.videostudio.app.data.Project
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Scene
import com.videostudio.app.data.Settings
import com.videostudio.app.data.Status
import com.videostudio.app.work.CardHelp
import com.videostudio.app.work.Jobs
import com.videostudio.app.work.PendingJobs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/** 3.55: the card tells waiting from stuck, says why, and its button does the right thing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V355Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun waitIdle(j: Jobs, id: String) { val until = System.currentTimeMillis() + 10_000; while (j.isRunning(id) && System.currentTimeMillis() < until) Thread.sleep(20) }
    private fun parked(why: String) = PendingJobs.Entry("x", Jobs.KIND_RENDER, "", 0, 0, notBefore = 2_000_000L, waitFor = why)
    private fun scripted(error: String, status: String = Status.SCRIPTED) =
        Project(id = "x", topic = "t").also { it.scenes = MutableList(3) { Scene(say = "One line.") }; it.writer = "gemini"; it.status = status; it.error = error }

    @Test fun waitingIsNotStuck() {
        for (why in listOf("net", "busy", "quota", "voice", "retry")) {
            val h = CardHelp.of(scripted("failed"), parked(why), now = 1_000_000L)!!
            assertTrue(why, h.waiting); assertEquals(why, CardHelp.Fix.NOW, h.fix)
        }
        assertEquals(CardHelp.Fix.BATTERY, CardHelp.of(scripted("failed"), parked("rest"), 1_000_000L)!!.fix)
        assertNull(CardHelp.of(scripted(""), null))
    }

    @Test fun stuckGetsTheRightFix() {
        fun fix(p: Project) = CardHelp.of(p, null)!!.also { assertFalse(it.waiting) }.fix
        assertEquals(CardHelp.Fix.REWRITE, fix(scripted("Not made, to protect your channel: weak hook")))
        assertEquals(CardHelp.Fix.REWRITE, fix(Project(id = "n", topic = "t").also { it.error = "No AI could write" }))
        assertEquals(CardHelp.Fix.RENDER, fix(scripted("Encoder failed")))
        // A finished video is only opened, never re-made or posted by this button.
        assertEquals(CardHelp.Fix.OPEN, fix(scripted("Upload failed", Status.RENDERED)))
        assertEquals(CardHelp.Fix.OPEN, fix(scripted("Upload failed", Status.POSTED)))
    }

    @Test fun runNowDoesNotWaitForThePlannedTime() {
        val store = ProjectStore(File(ctx.filesDir, "p355")); store.save(Project(id = "a1", topic = "t"))
        File(ctx.filesDir, "pending_jobs.json").delete()
        val calls = AtomicInteger()
        val j = Jobs(ctx, store, Settings(ctx)) { _, _, _ -> { _ -> if (calls.incrementAndGet() == 1) throw GeminiQuotaError("used up") } }
        j.online = { true }
        assertFalse("nothing parked", j.tryNow("a1"))
        j.run("a1", Jobs.KIND_RENDER); waitIdle(j, "a1")
        assertTrue(CardHelp.of(store.get("a1")!!, j.pending.get("a1"))!!.waiting)
        j.online = { false }
        assertFalse("offline: stays parked", j.tryNow("a1"))
        assertEquals("quota", j.pending.get("a1")!!.waitFor)
        j.online = { true }
        assertTrue(j.tryNow("a1")); waitIdle(j, "a1")
        assertEquals(2, calls.get()); assertNull(j.pending.get("a1"))
    }
}
