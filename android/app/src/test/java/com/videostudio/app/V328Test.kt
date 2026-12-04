package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Settings
import com.videostudio.app.upload.AutoPost
import com.videostudio.app.upload.Share
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 3.28: no-key posting to the Facebook PAGE, and auto-post through Upload-Post (one key, one-click sign-in). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V328Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    /** A fake Upload-Post: records each request, answers like the service. */
    private class FakeUploadPost {
        val server = ServerSocket(0); val seen = java.util.Collections.synchronizedList(ArrayList<String>())
        val base get() = "http://127.0.0.1:${server.localPort}"
        init { thread(isDaemon = true) { while (!server.isClosed) { val sock = runCatching { server.accept() }.getOrNull() ?: break
            thread(isDaemon = true) { runCatching { sock.use { s ->
                val inp = s.getInputStream(); val head = StringBuilder()
                while (!head.endsWith("\r\n\r\n")) { val b = inp.read(); if (b < 0) break; head.append(b.toChar()) }
                val len = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                val body = ByteArray(len); var r = 0; while (r < len) { val n = inp.read(body, r, len - r); if (n < 0) break; r += n }
                val first = head.lines().first(); seen += first + "\n" + head + String(body, Charsets.ISO_8859_1)
                val reply = when {
                    !head.contains("Authorization: Apikey KEY") -> 401 to """{"success":false,"message":"Invalid API key"}"""
                    first.contains("generate-jwt") -> 200 to """{"success":true,"access_url":"https://app.upload-post.com/connect?token=abc"}"""
                    first.contains("/facebook/pages") -> 200 to """{"success":true,"pages":[{"page_id":"111","name":"My Page"},{"page_id":"222","name":"Second Page"}]}"""
                    first.startsWith("GET /api/uploadposts/users") -> 200 to """{"success":true,"profiles":[{"username":"videostudio","social_accounts":{"instagram":"me","facebook":"me","tiktok":""}}]}"""
                    first.contains("/api/uploadposts/users") -> 200 to """{"success":true}"""
                    first.contains("/api/upload") -> 200 to """{"success":true,"results":{"instagram":{"success":true},"facebook":{"success":true},"tiktok":{"success":false,"error":"TikTok needs a paid plan"}}}"""
                    else -> 404 to "{}"
                }
                s.getOutputStream().write("HTTP/1.1 ${reply.first} X\r\nContent-Type: application/json\r\nContent-Length: ${reply.second.toByteArray().size}\r\nConnection: close\r\n\r\n${reply.second}".toByteArray())
            } } } } } }
        fun stop() = server.close()
    }

    @Test fun autoPostConnectsPicksThePageAndUploads() {
        val fake = FakeUploadPost()
        try {
            val ap = AutoPost("KEY", fake.base)
            assertEquals("https://app.upload-post.com/connect?token=abc", ap.connectUrl("videostudio"))
            assertEquals(setOf("instagram", "facebook"), ap.connected("videostudio"))
            assertEquals(listOf(AutoPost.Page("111", "My Page"), AutoPost.Page("222", "Second Page")), ap.facebookPages("videostudio"))
            val video = File.createTempFile("video", ".mp4").apply { writeBytes(ByteArray(2048) { it.toByte() }) }
            val r = ap.upload(video, "videostudio", listOf("instagram", "facebook", "tiktok"), "Title", mapOf("instagram" to "IG caption"), "111")
            assertEquals("Instagram: posted · Facebook Page: posted · TikTok: TikTok needs a paid plan", r)
            val up = fake.seen.last { it.startsWith("POST /api/upload ") }
            assertTrue("sends the page, the networks and the file", up.contains("name=\"facebook_page_id\"") && up.contains("111") && up.contains("name=\"platform[]\"") && up.contains("tiktok") && up.contains("filename=\"" + video.name))
            try { AutoPost("WRONG", fake.base).facebookPages("videostudio"); fail() } catch (e: AutoPost.AutoPostError) { assertTrue(e.message!!.contains("Invalid API key")) }
            try { ap.upload(video, "videostudio", listOf("facebook"), "T", emptyMap(), ""); fail() } catch (e: AutoPost.AutoPostError) { assertTrue(e.message!!.contains("Facebook Page")) }
        } finally { fake.stop() }
    }

    @Test fun noKeyPostingGoesToThePage() {
        val s = Settings(ctx).apply { fbPageName = "My Page"; igViaPage = false }
        assertEquals(listOf("tiktok", "instagram", "facebook_page"), Share.mainFor(setOf("tiktok", "instagram", "facebook", "facebook_page"), s))
        s.igViaPage = true
        assertEquals("Instagram is posted from the Page in Business Suite", listOf("tiktok", "facebook_page"), Share.mainFor(setOf("tiktok", "instagram", "facebook_page"), s))
        assertTrue(Share.hintFor("facebook_page", s).startsWith("Page: My Page."))
        assertEquals("without Business Suite: the Facebook app", listOf("tiktok", "facebook"), Share.mainFor(setOf("tiktok", "facebook"), s))
    }
}
