package com.videostudio.app

import android.graphics.Bitmap
import com.videostudio.app.ai.MediaFinder
import com.videostudio.app.ai.Translate
import com.videostudio.app.data.Project
import com.videostudio.app.data.Settings
import com.videostudio.app.upload.Captions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 3.30: 15-20 pictures (Wikipedia article galleries + a per-scene ladder), multi-language, Reels tactics. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V330Test {
    private fun src(path: String) = File("src/main/java/com/videostudio/app/$path").readText()

    /** A tiny web server: /media/<title> lists [n] photos, /img/<k>.jpg serves a different picture for each k. */
    private class Site(val n: Int) {
        val server = ServerSocket(0)
        val base get() = "http://127.0.0.1:${server.localPort}"
        val hits = java.util.concurrent.atomic.AtomicInteger()
        private fun jpeg(k: Int): ByteArray {
            val b = Bitmap.createBitmap(400, 600, Bitmap.Config.ARGB_8888)
            val r = java.util.Random(k.toLong())
            for (y in 0 until 600 step 4) for (x in 0 until 400 step 4) b.setPixel(x, y, r.nextInt() or (0xff shl 24))
            return ByteArrayOutputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it); it.toByteArray() }
        }
        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val s = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        s.use { sock ->
                            val path = sock.getInputStream().bufferedReader().readLine()?.split(" ")?.getOrNull(1).orEmpty()
                            hits.incrementAndGet()
                            val (type, body) = when {
                                path.startsWith("/media/") -> "application/json" to ("""{"items":[""" + (1..n).joinToString(",") { k ->
                                    """{"type":"image","title":"File:Photo_$k.jpg","srcset":[{"src":"$base/img/$k.jpg","scale":"1x"}]}"""
                                } + """,{"type":"image","title":"File:Company_logo.svg","srcset":[{"src":"$base/img/99.jpg"}]}]}""").toByteArray()
                                path.startsWith("/img/") -> "image/jpeg" to jpeg(path.removePrefix("/img/").removeSuffix(".jpg").toInt())
                                else -> "text/plain" to ByteArray(0)
                            }
                            val o = sock.getOutputStream()
                            o.write("HTTP/1.1 ${if (body.isEmpty()) 404 else 200} OK\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            o.write(body); o.flush()
                        }
                    }
                }
            }
        }
    }

    @Test fun articleGalleryGivesManyDifferentPicturesWithoutKeys() {
        val site = Site(12)
        val dir = File("build/v330").apply { deleteRecursively(); mkdirs() }
        val finder = MediaFinder(File(dir, "cache"), endpoints = MediaFinder.Endpoints(
            wikipedia = site.base + "/summary/", wikiMedia = site.base + "/media/", openverse = site.base + "/ov/", commons = site.base + "/c",
        ))
        assertEquals("logos and drawings are left out", 12, finder.articleImages("Nvidia").size)
        val got = (0 until 12).mapNotNull { finder.photo("", "Nvidia", File(dir, "p$it.jpg")) }
        assertEquals("12 different photos from one article", 12, got.size)
        assertEquals(12, got.map { it.file.readBytes().contentHashCode() }.distinct().size)
        assertTrue(got.all { "Wikimedia Commons" in it.credit })
        site.server.close()
    }

    @Test fun onlyRealPhotosFromArticles() {
        assertTrue(MediaFinder.usablePhoto("File:Nvidia_Headquarters.jpg"))
        for (bad in listOf("File:Nvidia_logo.svg", "File:Nvidia_logo.png", "File:Map_of_USA.jpg", "File:Revenue_chart.png", "File:Flag_of_Japan.png", "File:Diagram.jpg"))
            assertFalse(bad, MediaFinder.usablePhoto(bad))
        assertEquals(MediaFinder.fileKey("https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/X.jpg/1280px-X.jpg"),
            MediaFinder.fileKey("https://upload.wikimedia.org/wikipedia/commons/thumb/a/ab/X.jpg/330px-X.jpg?utm=1"))
    }

    @Test fun everySceneFillsItsPictureSlotsThroughALadder() {
        val p = src("work/Pipeline.kt")
        assertTrue("one picture per ~1.9 s of a scene", p.contains("fun slots(i: Int) = Math.round(est[i] / SceneMedia.Slideshow.EVERY)"))
        assertTrue("ladder: own search, article, named companies, topic, topic article", p.contains("for (b in brandNames) ladder += \"\" to b") && p.contains("ladder += \"\" to \"@topic\"") && p.contains("vision != null && topicQuery.isNotBlank() -> topicQuery"))
        assertTrue("the topic's own Wikipedia article", p.contains("finder.findArticle("))
        assertTrue("8 downloads at once", p.contains("newFixedThreadPool(8)"))
        assertTrue("picture check stays on", p.contains("checkedPhoto(q, w, g"))
        assertTrue("busy sites get a second try", src("ai/MediaFinder.kt").contains("Retry-After"))
        assertTrue("optional illustration only for idea scenes", p.contains("brandNames.isEmpty() && scene.wiki.isBlank()") && p.contains("finder.illustration("))
    }

    @Test fun translationsParseAndSubtitlesTime() {
        val reply = """{"es":{"title":"Hola","description":"Desc","lines":["uno","dos"]},"hi":{"title":"Namaste","description":"D","lines":["ek"]}}"""
        val out = Translate.parse(reply, listOf("es", "hi", "pt"), 2)
        assertEquals(setOf("es", "hi"), out.keys)
        assertEquals(listOf("uno", "dos"), out.getValue("es").lines)
        assertTrue("wrong line count keeps title only", out.getValue("hi").lines.isEmpty())
        val srt = Translate.srt(listOf("uno", "dos"), listOf(0.0 to 2.5, 2.5 to 61.25))
        assertTrue(srt.startsWith("1\n00:00:00,000 --> 00:00:02,500\nuno\n\n2\n00:00:02,500 --> 00:01:01,250\ndos"))
        assertEquals(listOf(0.0 to 2.5), Translate.readSpans(Translate.writeSpans(listOf(0.0 to 2.5))))
        assertTrue(Translate.prompt("T", "D", listOf("a"), listOf("es")).contains("Spanish (es)"))
    }

    @Test fun youTubeGetsLocalizationsAndSubtitleTracks() {
        val yt = src("upload/YouTube.kt")
        assertTrue(yt.contains("put(\"localizations\"") && yt.contains(",localizations"))
        assertTrue(yt.contains("youtube.force-ssl") && yt.contains("fun addCaption("))
        val p = src("work/Pipeline.kt")
        assertTrue(p.contains("addSubtitles(p, result.id, localized)") && p.contains("translations.json") && p.contains("spans.json"))
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val s = Settings(ctx)
        assertTrue("on by default", s.multiLanguage)
        assertEquals(Translate.DEFAULT, s.languages)
        assertEquals(5, s.subtitleTracks)
    }

    @Test fun reelsTacticsTeaserAndDelayedReveal() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val p = Project(id = "t", topic = "AI").apply { ytTitle = "AI test title"; teaser = "The AI passed every test. Then they checked how. 😳" }
        val s = Settings(ctx)
        assertTrue(Captions.forPlatform("instagram", p, s).startsWith("The AI passed every test."))
        assertTrue(Captions.forPlatform("youtube", p, s).startsWith("AI test title"))
        val prompts = src("ai/Prompts.kt")
        assertTrue(prompts.contains("DELAYED REVEAL") && prompts.contains("\"teaser\""))
        assertEquals(p.teaser, Project.fromJson(p.toJson()).teaser)
    }

    @Test fun liveTranslation() {
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty()
        assumeTrue(key.isNotBlank())
        val t0 = System.currentTimeMillis()
        val out = Translate.run(emptyList(), key, "Why Nvidia is worth more than Apple", "Nvidia's chips power AI.",
            listOf("Nvidia just passed Apple.", "Every AI model needs its chips.", "So who wins next?"), Translate.DEFAULT, log = { println("TRANSLATE $it") })
        println("TRANSLATE ${out.size} languages in ${(System.currentTimeMillis() - t0) / 1000} s: " + out.map { "${it.key}=${it.value.title}" })
        assertTrue(out.size >= 6 && out.values.count { it.lines.size == 3 } >= 6)
    }
}
