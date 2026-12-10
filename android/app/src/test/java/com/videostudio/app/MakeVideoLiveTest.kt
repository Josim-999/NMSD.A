package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.ai.Logo
import com.videostudio.app.ai.MediaFinder
import com.videostudio.app.data.Scene
import com.videostudio.app.render.AnimatedEmoji
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.SceneMedia
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.EdgeTts
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.nio.ByteBuffer

/**
 * LIVE_MAKE=1: makes a finished MP4 from build/make/script.json with the app's own engine (natural Edge voice, word
 * timings, real pictures and checked logos, split-screen 3D, captions, SkillFx), piping every frame into ffmpeg.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MakeVideoLiveTest {
    @Test fun make() {
        assumeTrue(System.getenv("LIVE_MAKE") == "1")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dir = File("build/make").apply { mkdirs() }
        val log = File(dir, "log.txt").apply { writeText("") }
        fun say(s: String) { println("MAKE $s"); log.appendText(s + "\n") }
        val json = JSONObject(File(dir, "script.json").readText())
        val topic = json.getString("topic")
        val arr = json.getJSONArray("scenes")
        val scenes = (0 until arr.length()).map { Scene.fromJson(arr.getJSONObject(it)) }
        say("auto brands: " + BrandSpotter.mark(scenes, topic + " " + json.optString("title")))

        val voice = EdgeTts.speak(scenes.joinToString(" ") { it.say }, System.getenv("MAKE_VOICE") ?: "en-US-AndrewMultilingualNeural", "+10%", File(dir, "voice.mp3"))
        say("voice ${voice.voice} ${"%.1f".format(voice.seconds)} s, ${voice.words.size} words")
        val tl = Timeline(scenes, voice.words, voice.seconds + 0.6)

        val finder = MediaFinder(File(dir, "media"), log = { say("media: $it") })
        val media = HashMap<Int, SceneMedia.Lazy>()
        scenes.forEachIndexed { i, s ->
            if (i > 0 && (s.type == "photo" || ScenePainter.wantsBackdrop(s.type))) {
                val f = File(dir, "photo_$i.jpg")
                val q = s.query.ifBlank { MediaFinder.keywords(s.text.ifBlank { s.say }, topic) }
                if (runCatching { finder.photo(q, s.wiki, f) }.getOrNull() != null) media[i] = SceneMedia.Lazy {
                    val b = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, b)
                    var sample = 1; while (b.outWidth / (sample * 2) >= 1080) sample *= 2
                    android.graphics.BitmapFactory.decodeFile(f.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })?.let { SceneMedia.Photo(it) }
                }
            }
        }
        val logos = HashMap<Int, Logo>(); val extras = HashMap<Int, List<Logo>>(); val cache = HashMap<String, Logo?>()
        fun logo(n: String, d: String) = cache.getOrPut(n + d) { runCatching { finder.logo(n, d) }.getOrNull() }
        scenes.forEachIndexed { i, s ->
            if (s.brand.isNotBlank()) logo(s.brand, s.domain)?.let { logos[i] = it }
            val ex = s.brands.mapNotNull { b -> logo(b.substringBefore('|'), b.substringAfter('|', "")) }
            if (ex.isNotEmpty()) extras[i] = ex
        }
        say("pictures ${media.size}, logos ${logos.size} + ${extras.values.sumOf { it.size }}")
        val emojis = scenes.map { it.emoji.trim() }.filter { it.isNotBlank() }.distinct()
        val animated = emojis.mapNotNull { e -> AnimatedEmoji.load(e, File(dir, "emoji"))?.let { e to it } }.toMap()
        val emphasis = scenes.indices.flatMap { i ->
            val e = scenes[i].emphasis.lowercase().filter { it.isLetterOrDigit() || it == '.' }
            tl.words.filter { it.scene == i && e.isNotBlank() && it.text.lowercase().filter { c -> c.isLetterOrDigit() || c == '.' }.trimEnd('.') == e.trimEnd('.') }.take(1).map { it.start }
        }
        val look = System.getenv("MAKE_LOOK")?.toIntOrNull()?.let { Look.of(it) } ?: Look(1, 1, 0)
        val painter = ScenePainter(ctx, scenes, tl, Palettes.find(System.getenv("MAKE_PALETTE") ?: "electric"), "", media, logos, look, emphasis, animated,
            motionPlan = MotionPlan(topic.hashCode(), scenes.map { it.type }, look), split3d = true, extraLogos = extras)

        val out = File(dir, "video.mp4")
        val ff = ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", "1080x1920", "-r", "30", "-i", "-",
            "-i", File(dir, "voice.mp3").absolutePath, "-c:v", "libx264", "-preset", "medium", "-crf", "19", "-pix_fmt", "yuv420p",
            "-c:a", "aac", "-b:a", "192k", "-af", "apad", "-t", "%.2f".format(tl.duration), "-movflags", "+faststart", out.absolutePath).redirectErrorStream(true).redirectOutput(File(dir, "ffmpeg.txt")).start()
        val frames = (tl.duration * 30).toInt()
        val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        val buf = ByteBuffer.allocate(1080 * 1920 * 4)
        val sink = ff.outputStream.buffered(1 shl 20)
        val start = System.currentTimeMillis()
        for (i in 0 until frames) {
            painter.draw(Canvas(bmp), i / 30.0)
            buf.clear(); bmp.copyPixelsToBuffer(buf); sink.write(buf.array())
            if (i % 30 == 0) { File(dir, "progress.txt").writeText("$i / $frames") }
            if (i == 45 || i == frames / 2) File(dir, "frame_$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        }
        sink.close(); ff.waitFor()
        painter.release()
        say("rendered $frames frames in ${(System.currentTimeMillis() - start) / 1000} s -> ${out.length() / 1024} KB, ffmpeg exit ${ff.exitValue()}")
    }
}
