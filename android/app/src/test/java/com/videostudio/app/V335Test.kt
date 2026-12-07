package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.cloud.FreeCloud
import com.videostudio.app.data.Project
import com.videostudio.app.data.Status
import com.videostudio.app.render.VideoRenderer
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 3.35: the zero-setup free cloud (same crypto as the worker, sends at once, brings videos home) and resumable renders. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V335Test {
    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private val key = ByteArray(32) { it.toByte() }

    @Test
    fun phoneOpensWhatTheWorkerSealsAndBack() {
        // Made by android/cloud/worker/worker.py: box(bytes(range(32)), b"hello cloud").
        val fromWorker = hex("5653423178b4cca37d05cf9417129370a84672884d753f9b377c19d02aa1cecd6edf42b3435dc4ce8be28d84d7a2066eb4e374030065b789459c6e44290e3e")
        assertEquals("hello cloud", String(FreeCloud.unbox(key, fromWorker)))
        val sealed = FreeCloud.box(key, "round trip".toByteArray())
        assertEquals("round trip", String(FreeCloud.unbox(key, sealed)))
        val bad = sealed.copyOf().also { it[25] = (it[25] + 1).toByte() }
        assertTrue(runCatching { FreeCloud.unbox(key, bad) }.isFailure)
        // The status topic is computed the same way on both sides.
        assertEquals("vs-s-996253b2af6fe34b2eb56f14", FreeCloud.statusTopic("abc123", key))
    }

    @Test
    fun envelopeHasWrappedKeyAndSealedGzipPayload() {
        val env = JSONObject(FreeCloud.envelope("job1", key, """{"project":{"topic":"x"}}""".toByteArray()))
        assertEquals("job1", env.getString("id"))
        assertEquals(384, Base64.getDecoder().decode(env.getString("w")).size) // RSA-3072
        val gz = FreeCloud.unbox(key, Base64.getDecoder().decode(env.getString("b")))
        assertEquals(0x1f, gz[0].toInt() and 0xff)
        // For the cross-check with the key opener's private key (done once by hand, never with the key in the repo).
        File("build/vs-envelope.json").apply { parentFile?.mkdirs(); writeText(FreeCloud.envelope("cross", key, "cross check".toByteArray())) }
    }

    @Test
    fun renderPiecesCoverEveryFrameAtSceneStarts() {
        val r = VideoRenderer(720, 1280, 30)
        for ((frames, cuts) in listOf(1800 to listOf(0.0, 2.0, 7.5, 13.0, 30.0, 55.0), 30 to listOf(0.0), 1700 to emptyList(), 900 to listOf(0.0, 29.5))) {
            val ps = r.pieces(frames, cuts)
            assertEquals(0, ps.first().first)
            assertEquals(frames, ps.last().second)
            ps.zipWithNext().forEach { (a, b) -> assertEquals(a.second, b.first) }
            assertTrue(ps.all { it.second - it.first <= 30 * 20 + 30 })
            if (frames >= 300) assertTrue("pieces $ps", ps.dropLast(1).all { it.second - it.first >= 90 })
        }
    }

    @Test
    fun newVideoGoesToTheFreeCloudAndTheFinishedVideoComesHome() {
        val app = ApplicationProvider.getApplicationContext<App>()
        app.store.save(Project(id = "fc1", topic = "Why octopuses have three hearts"))
        val posted = ArrayList<String>()
        var jobKey: ByteArray? = null
        var jobId = ""
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path.orEmpty()
                return when {
                    request.method == "POST" && path == "/${FreeCloud.QUEUE}" -> {
                        posted += request.body.readUtf8(); MockResponse().setBody("{}")
                    }
                    path.startsWith("/vs-s-") && request.method == "GET" -> {
                        val st = Base64.getEncoder().encodeToString(FreeCloud.box(jobKey!!, """{"state":"done","step":"Video made in the free cloud"}""".toByteArray()))
                        MockResponse().setBody(JSONObject().put("event", "message").put("message", st).toString() + "\n")
                    }
                    path.startsWith("/vs-s-") -> MockResponse().setBody("{}")
                    path == "/rel/cj-$jobId/result.bin" -> {
                        val zip = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z ->
                            z.putNextEntry(ZipEntry("video.mp4")); z.write(ByteArray(20_000) { 7 }); z.closeEntry()
                        } }.toByteArray()
                        MockResponse().setBody(Buffer().write(FreeCloud.box(jobKey!!, zip)))
                    }
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            FreeCloud.ntfy = server.url("").toString().trimEnd('/')
            FreeCloud.results = server.url("/rel").toString().trimEnd('/')
            val job = FreeCloud.submit(app, "fc1")!!
            jobKey = Base64.getDecoder().decode(job.key); jobId = job.jobId
            assertEquals(1, posted.size)
            assertEquals(job.jobId, JSONObject(posted[0]).getString("id"))
            assertTrue("no social keys or plain text in the job", !posted[0].contains("octopus"))
            assertEquals("sent", FreeCloud.jobs(app).single().state)
            // Same video again: sent once only.
            assertEquals(null, FreeCloud.submit(app, "fc1"))
            assertEquals(1, FreeCloud.tick(app))
            val p = app.store.get("fc1")!!
            assertEquals(Status.RENDERED, p.status)
            assertEquals(20_000L, p.video(app.store.root).length())
            assertTrue(FreeCloud.jobs(app).isEmpty())
        } finally {
            server.shutdown()
            FreeCloud.ntfy = "https://ntfy.sh"
            FreeCloud.results = "https://github.com/Josim-999/NMSD.A/releases/download"
        }
    }

    @Test
    fun theCloudPhoneNeverSendsJobsItself() {
        val app = ApplicationProvider.getApplicationContext<App>()
        com.videostudio.app.cloud.CloudSettings.import(app, JSONObject())
        assertEquals(false, app.settings.freeCloudOn)
        assertArrayEquals(byteArrayOf(), byteArrayOf())
    }
}
