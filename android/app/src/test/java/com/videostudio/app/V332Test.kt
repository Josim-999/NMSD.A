package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.cloud.CloudMake
import com.videostudio.app.cloud.CloudSettings
import com.videostudio.app.data.Project
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Settings
import com.videostudio.app.data.Status
import com.videostudio.app.work.Jobs
import com.videostudio.app.work.PendingJobs
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONObject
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
import java.util.concurrent.CountDownLatch

/** 3.32: every job finishes by itself after Android stops the app, and the free cloud phone makes a copy. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V332Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun src(path: String) = File("src/main/java/com/videostudio/app/$path").readText()
    private fun waitIdle(j: Jobs, id: String) { val until = System.currentTimeMillis() + 10_000; while (j.isRunning(id) && System.currentTimeMillis() < until) Thread.sleep(20) }

    @Test fun cloudFilesInRepoMatchTheApp() {
        // android/cloud/ holds readable copies of what the app writes into the owner's cloud repository.
        val yml = File("../cloud/make.yml"); val sh = File("../cloud/make.sh")
        if (System.getenv("WRITE_CLOUD") == "1") { yml.writeText(CloudMake.WORKFLOW_YML); sh.writeText(CloudMake.MAKE_SH) }
        assertEquals(CloudMake.WORKFLOW_YML, yml.readText())
        assertEquals(CloudMake.MAKE_SH, sh.readText())
        // Keys never appear in logs: the secret goes to a file, the file is removed, nothing echoes it.
        assertTrue(CloudMake.WORKFLOW_YML.contains("secrets.VS_SETTINGS") && CloudMake.MAKE_SH.contains("rm -f settings.json"))
        assertFalse(CloudMake.MAKE_SH.contains("cat settings.json"))
    }

    @Test fun jobKilledMidwayIsResumedAndFinishes() {
        val store = ProjectStore(File(ctx.filesDir, "p332")); val s = Settings(ctx)
        store.save(Project(id = "v1", topic = "Why the sky is blue"))
        // First app process: the render is still running when Android kills the app (the latch is never released).
        val never = CountDownLatch(1)
        val first = Jobs(ctx, store, s) { _, _, _ -> { _ -> never.await() } }
        first.run("v1", Jobs.KIND_RENDER)
        assertEquals("render", first.pending.get("v1")!!.kind)
        // New app process (opened again, or woken by the watchdog): the job is still on disk and starts again by itself.
        val ran = CopyOnWriteArrayList<String>()
        val second = Jobs(ctx, store, s) { id, kind, extra -> { _ -> ran += "$id/$kind/$extra" } }
        second.online = { true } // 3.33: offline jobs wait for the connection (the test phone reports none)
        assertEquals(1, second.resumePending())
        waitIdle(second, "v1")
        assertEquals(listOf("v1/render/"), ran)
        assertNull("finished jobs leave the list", second.pending.get("v1"))
        assertTrue(second.state.value["v1"]!!.log.first().startsWith("Resumed by itself"))
        assertEquals("Done", second.state.value["v1"]!!.step)
        assertEquals(0, second.resumePending()) // nothing twice
    }

    @Test fun whatEachJobNeedsIsKept() {
        val store = ProjectStore(File(ctx.filesDir, "p332b")); val s = Settings(ctx)
        store.save(Project(id = "v2", topic = "x"))
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> Thread.sleep(300) } }
        j.run("v2", Jobs.KIND_SCRIPT, Jobs.FEEDBACK + "shorter hook")
        assertEquals("fb:shorter hook", PendingJobs(File(ctx.filesDir, "pending_jobs.json")).get("v2")!!.extra)
        j.cancel("v2")
        assertNull("a job the owner stops is never resumed", j.pending.get("v2"))
    }

    @Test fun neverLoopsForever() {
        val store = ProjectStore(File(ctx.filesDir, "p332c")); val s = Settings(ctx)
        store.save(Project(id = "v3", topic = "x"))
        val j = Jobs(ctx, store, s) { _, _, _ -> { _ -> } }
        j.pending.put(PendingJobs.Entry("v3", Jobs.KIND_RENDER, "", System.currentTimeMillis(), Jobs.MAX_RESUMES))
        j.pending.put(PendingJobs.Entry("gone", Jobs.KIND_RENDER, "", System.currentTimeMillis(), 0))
        assertEquals(0, j.resumePending())
        // 3.53: after MAX_RESUMES kills the job rests and goes on by itself (it no longer gives up); a week-old job ends.
        val e = j.pending.get("v3")!!
        assertEquals("rest", e.waitFor); assertEquals(0, e.resumes); assertTrue(e.notBefore > System.currentTimeMillis())
        assertTrue(store.get("v3")!!.error.contains("goes on by itself"))
        assertNull(j.pending.get("gone"))
        j.pending.put(PendingJobs.Entry("v3", Jobs.KIND_RENDER, "", System.currentTimeMillis() - Jobs.MAX_AGE_MS - 1, 0))
        assertEquals(0, j.resumePending())
        assertTrue(j.pending.all().isEmpty())
        assertTrue(store.get("v3")!!.error.contains("tap the button again"))
    }

    @Test fun backgroundServiceAndWatchdogWired() {
        val svc = src("work/JobService.kt")
        assertTrue("sticky service", svc.contains("return START_STICKY") && svc.contains("jobs.resumePending()"))
        assertTrue("Android 15 media processing + timeout", svc.contains("FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING") && svc.contains("override fun onTimeout("))
        val bj = src("work/BackgroundJob.kt")
        assertTrue("watchdog", bj.contains("fun scheduleWatch(") && bj.contains("KIND_WATCH") && bj.contains(".setPersisted(true)"))
        assertTrue("app start resumes", src("App.kt").contains("jobs.resumePending()"))
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("FOREGROUND_SERVICE_MEDIA_PROCESSING") && manifest.contains("dataSync|mediaProcessing"))
        assertTrue("cloud entry only for adb", manifest.contains("android.permission.DUMP"))
        assertFalse(Regex("jobs\\.start\\(").containsMatchIn(src("ui/ProjectScreen.kt") + src("ui/NewVideoScreen.kt")))
    }

    @Test fun cloudGetsAiKeysButNeverSocialSignIns() {
        val p = CloudSettings.shared(ctx).edit()
        p.putString("gemini_key", "g1").putString("pexels_key", "px").putString("voice", "v").putBoolean("fps60", true)
            .putString("yt_refresh", "secret").putString("buffer_key", "b").putString("autopost_key", "a").putString("cloud_token", "t")
            .putString("used_topics", "x").commit()
        val o = CloudSettings.export(ctx)
        assertTrue(o.has("gemini_key") && o.has("pexels_key") && o.has("voice") && o.has("fps60"))
        for (k in listOf("yt_refresh", "buffer_key", "autopost_key", "cloud_token", "used_topics")) assertFalse(k, o.has(k))
        CloudSettings.shared(ctx).edit().clear().commit()
        CloudSettings.import(ctx, o)
        val s = Settings(ctx)
        assertEquals("g1", s.geminiKey)
        assertFalse("the cloud phone never sends to the cloud", s.cloudOn)
        assertTrue(s.askedBattery)
        assertFalse("the cloud phone renders on the processor (stored as text, never a boolean)", s.gpuRender)
    }

    /** A fake GitHub that remembers what the app did. */
    private class FakeGitHub(val video: ByteArray? = null) : Dispatcher() {
        val calls = CopyOnWriteArrayList<String>()
        val bodies = HashMap<String, String>()
        var base = ""
        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = request.path!!.substringBefore('?')
            val key = "${request.method} $path"
            calls += key
            bodies[key] = request.body.readUtf8()
            fun json(code: Int, s: String) = MockResponse().setResponseCode(code).setBody(s)
            return when {
                key == "GET /user" -> json(200, """{"login":"owner"}""")
                key == "GET /repos/owner/videostudio-cloud" -> json(200, """{"default_branch":"main"}""")
                key.startsWith("GET /repos/owner/videostudio-cloud/contents/") -> json(404, "{}")
                key.startsWith("PUT /repos/owner/videostudio-cloud/contents/") -> json(201, "{}")
                key.startsWith("GET /repos/owner/videostudio-cloud/releases/tags/app-") ->
                    json(200, """{"id":1,"upload_url":"$base/upload/1{?name,label}","assets":[]}""")
                key == "POST /upload/1" -> json(201, "{}")
                key == "GET /repos/owner/videostudio-cloud/actions/secrets/public-key" ->
                    json(200, """{"key_id":"k1","key":"${java.util.Base64.getEncoder().encodeToString(ByteArray(32) { 9 })}"}""")
                key == "PUT /repos/owner/videostudio-cloud/actions/secrets/VS_SETTINGS" -> json(201, "")
                key == "POST /repos/owner/videostudio-cloud/actions/workflows/make.yml/dispatches" -> MockResponse().setResponseCode(204)
                key.startsWith("GET /repos/owner/videostudio-cloud/releases/tags/job-") ->
                    if (video == null) json(404, "{}") else json(200, """{"id":7,"assets":[{"name":"video.mp4","id":70},{"name":"project.json","id":71}]}""")
                key == "GET /repos/owner/videostudio-cloud/releases/assets/70" -> MockResponse().setBody(Buffer().write(video!!))
                key == "GET /repos/owner/videostudio-cloud/releases/assets/71" ->
                    json(200, Project(id = "c1", topic = "Cloud topic", title = "Made in the cloud").toJson().toString())
                key.startsWith("DELETE") -> MockResponse().setResponseCode(204)
                else -> json(404, "{}")
            }
        }
    }

    @Test fun cloudSetupSendAndComeHome() {
        val app = ctx.applicationContext as App
        val fake = FakeGitHub(video = ByteArray(5000) { 1 })
        val server = MockWebServer().apply { dispatcher = fake; start() }
        fake.base = server.url("").toString().trimEnd('/')
        CloudMake.apiBase = fake.base
        try {
            val s = app.settings
            assertEquals("owner/videostudio-cloud", CloudMake.setup(s, "tok"))
            assertTrue(fake.calls.contains("PUT /repos/owner/videostudio-cloud/contents/.github/workflows/make.yml"))
            assertTrue(CloudMake.ready(s))
            s.geminiKey = "secret-gemini"
            app.store.save(Project(id = "c1", topic = "Cloud topic").apply { status = Status.SCRIPTED })
            val jobId = CloudMake.send(ctx, s, app.store, "c1")
            assertTrue(fake.calls.contains("POST /upload/1")) // the same app goes up once per version
            val secret = JSONObject(fake.bodies["PUT /repos/owner/videostudio-cloud/actions/secrets/VS_SETTINGS"]!!)
            assertEquals("k1", secret.getString("key_id"))
            assertFalse("keys only encrypted", secret.toString().contains("secret-gemini"))
            assertTrue(fake.bodies["POST /repos/owner/videostudio-cloud/actions/workflows/make.yml/dispatches"]!!.contains(jobId))
            assertEquals(1, s.cloudJobs.size)
            // The phone was killed and never finished: the cloud video comes home by itself.
            assertEquals(1, CloudMake.collect(ctx))
            val p = app.store.get("c1")!!
            assertEquals(Status.RENDERED, p.status)
            assertEquals("Made in the cloud", p.title)
            assertEquals(5000L, p.video(app.store.root).length())
            assertTrue(s.cloudJobs.isEmpty())
            assertTrue("cleaned up", fake.calls.any { it.startsWith("DELETE /repos/owner/videostudio-cloud/releases/7") })
        } finally { CloudMake.apiBase = com.videostudio.app.cloud.GitHub.API; server.shutdown() }
    }
}
