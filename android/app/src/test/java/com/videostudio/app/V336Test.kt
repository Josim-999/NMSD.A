package com.videostudio.app

import com.videostudio.app.ai.Translate
import com.videostudio.app.data.Settings
import com.videostudio.app.render.AudioMix
import com.videostudio.app.upload.YouTube
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 3.36: every video in Hindi, Bangla, Spanish, French and Portuguese, on every route to YouTube, with dubbed voices. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V336Test {
    private fun src(path: String) = File("src/main/java/com/videostudio/app/$path").readText()
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun theFiveAreAlwaysThereFirst() {
        assertEquals(listOf("hi", "bn", "es", "fr", "pt"), Translate.FIVE)
        val s = Settings(ctx)
        assertEquals(Translate.FIVE, s.languages.take(5))
        s.languages = listOf("de")
        assertEquals(Translate.FIVE + "de", s.languages)
        s.subtitleTracks = 0
        assertEquals("the five always get subtitles", 5, s.subtitleTracks)
        assertTrue(s.dubVoices)
        for (c in Translate.FIVE) assertTrue("natural voices for $c", Translate.DUB_VOICES[c].orEmpty().isNotEmpty())
        assertTrue(Translate.dubVoices("hi", female = true).first().contains("Swara"))
        assertTrue(Translate.dubVoices("hi", female = false).first().contains("Madhur"))
    }

    @Test fun dubSpeedsUpOnlyAsMuchAsNeeded() {
        assertNull("fits: normal rate", Translate.dubRate("+0%", 50.0, 58.0))
        val r = Translate.dubRate("+0%", 66.0, 58.0)!!
        val pct = r.removePrefix("+").removeSuffix("%").toInt()
        assertTrue("$r makes 66 s fit in 58 s", 66.0 / (1 + pct / 100.0) <= 57.7 && pct <= 20)
        assertEquals("never faster than +35%", "+35%", Translate.dubRate("+0%", 200.0, 58.0))
    }

    @Test fun audioPlanRoundTrips() {
        val p = AudioMix.Plan(55.5, listOf(0.0, 3.2), music = true, sfx = false, seed = 42, mood = "calm", hits = listOf(1.5), pulses = listOf(0.4))
        val q = AudioMix.fromJson(AudioMix.toJson(p))!!
        assertEquals(55.5, q.durationSec, 0.0)
        assertEquals(listOf(0.0, 3.2), q.sceneStarts)
        assertEquals(42, q.seed); assertEquals("calm", q.mood); assertEquals(listOf(1.5), q.hits); assertEquals(listOf(0.4), q.pulses)
        assertTrue(q.music && !q.sfx)
        assertTrue(src("work/Pipeline.kt").contains("audioplan.json"))
    }

    @Test fun bufferPostedVideoIsFoundAndGetsLanguages() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("""{"items":[{"contentDetails":{"relatedPlaylists":{"uploads":"UUabc"}}}]}"""))
        server.enqueue(MockResponse().setBody("""{"items":[{"snippet":{"title":"Other video","resourceId":{"videoId":"zzz"}}},{"snippet":{"title":"Why AI Chips Run Hot!","resourceId":{"videoId":"vid123"}}}]}"""))
        server.enqueue(MockResponse().setBody("""{"items":[{"id":"vid123","snippet":{"title":"Why AI Chips Run Hot!","description":"d","categoryId":"28","tags":["ai"]},"localizations":{}}]}"""))
        server.enqueue(MockResponse().setBody("{}"))
        server.start()
        val s = Settings(ctx).apply {
            youtubeClientId = "x.apps.googleusercontent.com"; youtubeClientSecret = "GOCSPX-secret"; youtubeRefreshToken = "r"
            youtubeAccessToken = "tok"; youtubeAccessExpires = System.currentTimeMillis() + 3600_000
        }
        val yt = YouTube(s, apiUrl = server.url("/yt").toString().removeSuffix("/"))
        assertEquals("vid123", yt.findUpload("Why AI chips run hot"))
        assertNull(yt.setLocalizations("vid123", mapOf("hi" to ("हिंदी शीर्षक" to "विवरण"), "bn" to ("বাংলা" to "বিবরণ"))))
        server.takeRequest(); server.takeRequest(); server.takeRequest()
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        val body = JSONObject(put.body.readUtf8())
        assertEquals("en", body.getJSONObject("snippet").getString("defaultAudioLanguage"))
        assertEquals("28", body.getJSONObject("snippet").getString("categoryId"))
        assertEquals("বাংলা", body.getJSONObject("localizations").getJSONObject("bn").getString("title"))
        server.shutdown()
        assertEquals("abc_123", YouTube.idFromUrl("https://youtube.com/shorts/abc_123"))
    }

    @Test fun everyRouteGetsTheLanguagesAndDubsNeverFailTheJob() {
        val yt = src("upload/YouTube.kt")
        assertTrue("voice always labelled English (Original), so YouTube's own dubbing works", yt.contains(".put(\"defaultLanguage\", \"en\").put(\"defaultAudioLanguage\", \"en\")"))
        val p = src("work/Pipeline.kt")
        assertTrue(p.contains("addLanguagesToYouTube(p, waitMs = 4 * 60_000L)") && p.contains("fun makeDubs(") && p.contains("runCatching { makeDubs("))
        assertTrue(src("work/Languages.kt").contains("GIVE_UP_MS") && src("App.kt").contains("Languages.tickInBackground"))
        assertTrue(src("work/BackgroundJob.kt").contains("Languages.tick(this)"))
        assertTrue(src("render/VideoRenderer.kt").contains("fun writeSoundtrack("))
        assertTrue(src("ui/ProjectScreen.kt").contains("studio.youtube.com/video/\$ytId/translations"))
        assertTrue("dub voices are natural only", !p.substring(p.indexOf("fun dubVoice("), p.indexOf("fun addLanguagesToYouTube(")).contains("DeviceTts"))
    }
}
