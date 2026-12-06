package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.GeminiQuotaError
import com.videostudio.app.data.Project
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Settings
import com.videostudio.app.work.Jobs
import com.videostudio.app.work.Net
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/** 3.33: put a headline, close the app: offline, used-up free AIs or a missing voice never stop the video. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V333Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun src(path: String) = File("src/main/java/com/videostudio/app/$path").readText()
    private fun waitIdle(j: Jobs, id: String) { val until = System.currentTimeMillis() + 10_000; while (j.isRunning(id) && System.currentTimeMillis() < until) Thread.sleep(20) }
    private fun setup(dir: String, id: String): Pair<ProjectStore, Settings> {
        val store = ProjectStore(File(ctx.filesDir, dir)); store.save(Project(id = id, topic = "How data centres stay cool"))
        File(ctx.filesDir, "pending_jobs.json").delete()
        return store to Settings(ctx)
    }

    @Test fun offlineWaitsAndFinishesOnceOnline() {
        val (store, s) = setup("p333a", "a1")
        val calls = AtomicInteger()
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> if (calls.incrementAndGet() == 1) throw java.net.UnknownHostException("Unable to resolve host") } }
        j.online = { false }
        j.run("a1", Jobs.KIND_RENDER)
        waitIdle(j, "a1")
        val e = j.pending.get("a1")!!
        assertEquals("kept, waiting for the connection", "net", e.waitFor)
        assertTrue(store.get("a1")!!.error.contains("goes on by itself as soon as the phone is online"))
        assertTrue(j.state.value["a1"]!!.step.startsWith("Waiting"))
        assertEquals("nothing starts while offline", 0, j.resumePending(force = true))
        // Mobile data turned on: the network callback / online job resumes it, no tap needed.
        j.online = { true }
        assertEquals(1, j.resumePending(force = true))
        waitIdle(j, "a1")
        assertEquals("Done", j.state.value["a1"]!!.step)
        assertNull(j.pending.get("a1"))
        assertEquals(2, calls.get())
    }

    @Test fun usedUpFreeAisTryAgainByThemselvesUntilDone() {
        val (store, s) = setup("p333b", "b1")
        val calls = AtomicInteger()
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> if (calls.incrementAndGet() <= 2) throw GeminiQuotaError("Every free AI model is used up") } }
        j.online = { true }
        j.run("b1", Jobs.KIND_SCRIPT, Jobs.AUTO)
        waitIdle(j, "b1")
        var e = j.pending.get("b1")!!
        assertEquals("quota", e.waitFor)
        assertTrue("waits about 10 minutes", e.notBefore - System.currentTimeMillis() in 9 * 60_000L..11 * 60_000L)
        assertEquals(Jobs.AUTO, e.extra) // the retry is still the whole chain: script, then the video
        assertTrue(store.get("b1")!!.error.contains("write it again by itself"))
        assertEquals("not due yet", 0, j.resumePending())
        assertEquals("opening the app right after does not hammer the AIs", 0, j.resumePending(force = true))
        // The waiting time passes (Android's watchdog wakes the app): it goes again, twice, and finishes.
        j.pending.put(e.copy(notBefore = 0L)); assertEquals(1, j.resumePending()); waitIdle(j, "b1")
        e = j.pending.get("b1")!!
        assertEquals(2, e.attempts)
        assertTrue("second wait is longer", e.notBefore - System.currentTimeMillis() > 15 * 60_000L)
        assertEquals("a planned retry is not a kill", 0, e.resumes)
        j.pending.put(e.copy(notBefore = 0L)); assertEquals(1, j.resumePending()); waitIdle(j, "b1")
        assertNull(j.pending.get("b1"))
        assertEquals("Done", j.state.value["b1"]!!.step)
    }

    @Test fun missingNaturalVoiceWaitsAndRetries() {
        val (store, s) = setup("p333c", "c1")
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> throw com.videostudio.app.voice.NoNaturalVoice("no natural voice") } }
        j.online = { true }
        j.run("c1", Jobs.KIND_RENDER)
        waitIdle(j, "c1")
        assertEquals("voice", j.pending.get("c1")!!.waitFor)
    }

    @Test fun unknownErrorsRetryButNotForever() {
        val (store, s) = setup("p333d", "d1")
        val ran = CopyOnWriteArrayList<Int>()
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> ran += 1; throw IllegalStateException("something odd") } }
        j.online = { true }
        j.run("d1", Jobs.KIND_RENDER)
        waitIdle(j, "d1")
        assertEquals("retry", j.pending.get("d1")!!.waitFor)
        j.pending.put(j.pending.get("d1")!!.copy(attempts = Jobs.MAX_ATTEMPTS, notBefore = 0L))
        j.resumePending(); waitIdle(j, "d1")
        assertNull("gives up after the limit and says so", j.pending.get("d1"))
        assertTrue(store.get("d1")!!.error.contains("something odd"))
    }

    @Test fun stoppedOrDeletedNeverComeBack() {
        val (store, s) = setup("p333e", "e1")
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> Thread.sleep(200); throw java.net.UnknownHostException("x") } }
        j.online = { true }
        j.run("e1", Jobs.KIND_RENDER); j.cancel("e1"); waitIdle(j, "e1")
        assertNull(j.pending.get("e1"))
    }

    @Test fun networkErrorsAreRecognised() {
        assertTrue(Net.isNetworkError(RuntimeException("wrap", java.net.SocketTimeoutException("timeout"))))
        assertTrue(Net.isNetworkError(java.io.IOException("Unable to resolve host \"api\"")))
        assertFalse(Net.isNetworkError(IllegalStateException("bad json")))
    }

    @Test fun wakesWithoutTheOwner() {
        val bj = src("work/BackgroundJob.kt")
        assertTrue("online job", bj.contains("fun scheduleOnline(") && bj.contains("setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)") && bj.contains("KIND_ONLINE"))
        assertTrue("old half-way retries hand over to the full chain", bj.contains("app.jobs.pending.get(id) != null) return watch(params, online = true)"))
        val app = src("App.kt")
        assertTrue("back online", app.contains("registerDefaultNetworkCallback") && app.contains("jobs.resumePending(force = true)"))
        val jobs = src("work/Jobs.kt")
        assertTrue("a draft without AI is written again, then the video", jobs.contains("q.writer == Pipeline.BUILT_IN") && jobs.contains("copy(kind = KIND_RENDER"))
        assertTrue(Jobs.MAX_AGE_MS >= 7 * 24 * 3600_000L && Jobs.MAX_RESUMES >= 25)
        // Old saved records (3.32) still load.
        val f = File(ctx.filesDir, "old_pending.json"); f.writeText("""[{"id":"x","kind":"render","extra":"","since":5,"resumes":1}]""")
        assertEquals(PendingJobs.Entry("x", "render", "", 5, 1), PendingJobs(f).all().single())
    }
}
