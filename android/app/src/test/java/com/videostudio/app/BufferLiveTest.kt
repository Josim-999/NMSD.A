package com.videostudio.app

import com.videostudio.app.upload.BufferPost
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 3.31 live check of the real Buffer calls: LIVE_BUFFER=1 LIVE_BUFFER_KEY=<key> LIVE_BUFFER_VIDEO=<mp4>.
 * Makes DRAFTS only (nothing is published) on Instagram, Facebook and TikTok, then deletes them. Never commit a key.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BufferLiveTest {
    @Test fun realAccountUploadDraftDelete() {
        assumeTrue(System.getenv("LIVE_BUFFER") == "1")
        val log = StringBuilder()
        val b = BufferPost(System.getenv("LIVE_BUFFER_KEY") ?: "proxy-injected")
        val org = b.organizations().first(); log.appendLine("org ok, ${b.organizations().size} org(s)")
        val chans = b.channels(org.id).filter { it.service in setOf("instagram", "facebook", "tiktok") }
        log.appendLine("channels: " + chans.joinToString { it.service + "/" + it.type })
        assertTrue(chans.isNotEmpty())
        val video = File(System.getenv("LIVE_BUFFER_VIDEO") ?: "/tmp/claude-0/test_short.mp4")
        val t0 = System.currentTimeMillis()
        val asset = b.uploadVideo(video, org.id)
        log.appendLine("upload ${video.length()} bytes -> asset in ${System.currentTimeMillis() - t0} ms")
        for (c in chans) {
            val err = b.post(c, asset, "Video Studio test draft (deleted automatically) #test", "Test draft", aiLabel = true, draft = true)
            log.appendLine("${c.service}: draft " + (err ?: "ok id=${b.lastPostId}"))
            assertNull(err)
            val id = b.lastPostId; assertNotNull(id)
            val del = b.delete(id!!)
            log.appendLine("${c.service}: delete " + (del ?: "ok"))
            assertNull(del)
        }
        File("build/live_buffer_log.txt").writeText(log.toString())
    }
}
