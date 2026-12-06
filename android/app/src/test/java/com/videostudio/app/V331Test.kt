package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Project
import com.videostudio.app.data.Settings
import com.videostudio.app.data.TopicMemory
import com.videostudio.app.upload.BufferPost
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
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

/** 3.31: one-tap Instagram / Facebook / TikTok posting through the owner's Buffer, and never the same topic twice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V331Test {
    private fun src(path: String) = File("src/main/java/com/videostudio/app/$path").readText()

    @Test fun bufferFindsChannelsUploadsOnceAndPostsReels() {
        val api = MockWebServer(); val up = MockWebServer()
        api.enqueue(MockResponse().setBody("""{"data":{"account":{"organizations":[{"id":"org1","name":"My org"}]}}}"""))
        api.enqueue(MockResponse().setBody("""{"data":{"channels":[
            {"id":"ig","name":"me","displayName":"Me IG","service":"instagram","type":"business","isDisconnected":false},
            {"id":"fb","name":"page","displayName":"My Page","service":"facebook","type":"page","isDisconnected":false},
            {"id":"tt","name":"me","displayName":"","service":"tiktok","type":"business","isDisconnected":false},
            {"id":"old","name":"x","displayName":"Old","service":"twitter","type":"profile","isDisconnected":true}]}}"""))
        repeat(3) { api.enqueue(MockResponse().setBody("""{"data":{"createPost":{"__typename":"PostActionSuccess","post":{"id":"p$it","status":"sent"}}}}""")) }
        up.enqueue(MockResponse().setResponseCode(201).setBody("""{"id":"asset9","type":"video","status":"ready"}"""))
        api.start(); up.start()
        try {
            val b = BufferPost("k", api.url("/").toString(), up.url("/uploads").toString())
            val org = b.organizations().single()
            assertEquals("org1", org.id)
            val chans = b.channels(org.id)
            assertEquals(listOf("ig", "fb", "tt"), chans.map { it.id }) // disconnected channels are left out
            assertEquals("TikTok (me)", BufferPost.label(chans[2]))
            val video = File.createTempFile("vid", ".mp4").apply { writeBytes(ByteArray(4096) { it.toByte() }) }
            assertEquals("asset9", b.uploadVideo(video, org.id))
            val tus = up.takeRequest()
            assertEquals("1.0.0", tus.getHeader("Tus-Resumable"))
            assertEquals("4096", tus.getHeader("Upload-Length"))
            assertEquals("Bearer k", tus.getHeader("Authorization"))
            assertTrue(tus.getHeader("Upload-Metadata")!!.contains("organizationId "))
            assertEquals(4096L, tus.bodySize)
            for (c in chans) assertNull(b.post(c, "asset9", "caption #ai", "Title", aiLabel = true))
            api.takeRequest(); api.takeRequest()
            val ig = JSONObject(api.takeRequest().body.readUtf8()).getJSONObject("variables").getJSONObject("input")
            assertEquals("reel", ig.getJSONObject("metadata").getJSONObject("instagram").getString("type"))
            assertEquals("shareNow", ig.getString("mode"))
            assertEquals("automatic", ig.getString("schedulingType"))
            assertEquals("asset9", ig.getJSONArray("assets").getJSONObject(0).getJSONObject("video").getString("id"))
            val fb = JSONObject(api.takeRequest().body.readUtf8()).getJSONObject("variables").getJSONObject("input")
            assertEquals("reel", fb.getJSONObject("metadata").getJSONObject("facebook").getString("type"))
            val tt = JSONObject(api.takeRequest().body.readUtf8()).getJSONObject("variables").getJSONObject("input")
            assertTrue(tt.getJSONObject("metadata").getJSONObject("tiktok").getBoolean("isAiGenerated"))
        } finally { api.shutdown(); up.shutdown() }
    }

    @Test fun bufferErrorsAreReadableNotCrashes() {
        val api = MockWebServer()
        api.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
        api.enqueue(MockResponse().setBody("""{"data":{"createPost":{"__typename":"InvalidInputError","message":"Video too long for TikTok"}}}"""))
        api.start()
        try {
            val b = BufferPost("bad", api.url("/").toString())
            val err = runCatching { b.organizations() }.exceptionOrNull()!!
            assertTrue(err.message!!.contains("publish.buffer.com"))
            assertEquals("Video too long for TikTok", b.post(BufferPost.Channel("t", "me", "tiktok", "business"), "a", "x", "t", false))
            assertTrue(runCatching { BufferPost("").organizations() }.exceptionOrNull()!!.message!!.contains("API key"))
        } finally { api.shutdown() }
    }

    @Test fun largeVideosGoUpInParts() {
        val up = MockWebServer()
        up.enqueue(MockResponse().setResponseCode(201).setHeader("Location", "/uploads/abc"))
        up.enqueue(MockResponse().setResponseCode(204).setHeader("Upload-Offset", (BufferPost.CHUNK).toString()))
        up.enqueue(MockResponse().setResponseCode(200).setBody("""{"id":"big1","status":"ready"}"""))
        up.start()
        try {
            val f = File.createTempFile("big", ".mp4")
            java.io.RandomAccessFile(f, "rw").use { it.setLength(BufferPost.SINGLE_MAX + 1) }
            assertEquals("big1", BufferPost("k", "http://unused", up.url("/uploads").toString()).uploadVideo(f, "org"))
            assertEquals("POST", up.takeRequest().method)
            val p1 = up.takeRequest(); assertEquals("PATCH", p1.method); assertEquals("0", p1.getHeader("Upload-Offset"))
            assertTrue(p1.path!!.endsWith("/uploads/abc"))
            f.delete()
        } finally { up.shutdown() }
    }

    @Test fun bufferSettingsRemembered() {
        val s = Settings(ApplicationProvider.getApplicationContext())
        s.bufferChannels = listOf(BufferPost.Channel("ig", "Me IG", "instagram", "business"), BufferPost.Channel("tt", "Me", "tiktok", "business"))
        s.bufferChosen = listOf("ig", "tt")
        assertEquals("Me IG", s.bufferChannels[0].name)
        assertEquals("instagram", s.bufferChannels[0].service)
        assertEquals(listOf("ig", "tt"), s.bufferChosen)
    }

    @Test fun sameTopicInOtherWordsIsCaught() {
        assertTrue(TopicMemory.same("How Nvidia became worth 4 trillion", "Nvidia's 4 trillion valuation explained"))
        assertTrue(TopicMemory.same("Why your phone battery dies faster in the cold", "phone batteries die faster in cold weather"))
        assertTrue(TopicMemory.same("Bitcoin", "bitcoin"))
        assertTrue(TopicMemory.same("The secret story behind Tesla's Cybertruck", "Tesla Cybertruck"))
        assertFalse(TopicMemory.same("Why your phone battery dies faster in the cold", "How phone cameras fake night photos"))
        assertFalse(TopicMemory.same("Nvidia's 4 trillion valuation", "Apple's 4 trillion valuation"))
        assertFalse(TopicMemory.same("OpenAI's newest model", "Google's newest Gemini model"))
    }

    @Test fun historySurvivesDeletedProjectsAndFeedsTheScript() {
        val s = Settings(ApplicationProvider.getApplicationContext())
        s.addUsedTopic("How Nvidia became worth 4 trillion")
        s.addUsedTopic("Tesla Cybertruck")
        s.addUsedTopic("tesla cybertruck") // no duplicates
        assertEquals(2, s.usedTopics.size)
        val live = Project(id = "a", topic = "Why the ocean is salty")
        val h = TopicMemory.history(s, listOf(live))
        assertEquals(listOf("How Nvidia became worth 4 trillion"), TopicMemory.repeats("Nvidia 4 trillion valuation", h))
        assertEquals(listOf("Why the ocean is salty"), TopicMemory.repeats("ocean salty why", h))
        assertTrue(TopicMemory.repeats("Why octopuses have three hearts", h).isEmpty())
        val p = Project(id = "b", topic = "Nvidia 4 trillion", avoid = listOf("How Nvidia became worth 4 trillion"))
        assertEquals(p.avoid, Project.fromJson(p.toJson()).avoid)
        val prompt = com.videostudio.app.ai.Prompts.script(p, "", "", "")
        assertTrue(prompt.contains("ALREADY MADE on this subject"))
        assertTrue(prompt.contains("How Nvidia became worth 4 trillion"))
        assertFalse(com.videostudio.app.ai.Prompts.script(Project(id = "c", topic = "x"), "", "", "").contains("ALREADY MADE"))
    }

    @Test fun wiredIntoTheApp() {
        val ui = src("ui/ProjectScreen.kt")
        assertTrue(ui.contains("BufferSetup(app)") && ui.contains("BufferUpload(app, p, freshProject)") && ui.contains("AutoPostSetup(app)"))
        assertTrue(src("work/Pipeline.kt").contains("fun postWithBuffer(p: Project)"))
        val nv = src("ui/NewVideoScreen.kt")
        assertTrue(nv.contains("TopicMemory.repeats(topic, history)") && nv.contains("(repeats.isEmpty() || newAngle)") && nv.contains("s.addUsedTopic(p.topic)"))
        // The key is typed by the owner on the phone; never shipped in the app.
        assertFalse(src("upload/BufferPost.kt").contains(Regex("Bearer [A-Za-z0-9_-]{20,}")))
    }
}
