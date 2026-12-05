package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.SceneMedia
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.CastVoices
import com.videostudio.app.voice.Word
import com.videostudio.app.work.Dub
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.31: Fun Video Studio (funny skits, cast voices, dubbed languages) and the 15-20 pictures fix. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V331FunTest {
    private val answer = """
{"title":"The Sleep Dream","header":"When dreams get real 😂😂",
 "cast":[{"name":"Leo","gender":"male","age":"kid","shirt":"#2F80ED"},{"name":"Ms Rose","gender":"female","age":"adult","shirt":"bad"}],
 "scenes":[
  {"say":"Leo, what is your biggest dream?","type":"skit","speaker":1,"pose":"talk","setting":"classroom","query":"teacher classroom","emphasis":"dream"},
  {"say":"Sleep.","type":"skit","speaker":0,"pose":"proud","setting":"classroom","query":"boy sleeping desk","emphasis":"Sleep"},
  {"say":"Any bigger dreams?","type":"skit","speaker":1,"pose":"think","setting":"classroom","query":"","emphasis":"bigger"},
  {"say":"Sleeping without an alarm.","type":"skit","speaker":0,"pose":"weird","setting":"moon","query":"alarm clock bed","emphasis":"alarm","cut":true},
  {"say":"That is not a dream, that is a plan!","type":"skit","speaker":7,"pose":"shock","query":"shocked teacher","emphasis":"plan"}
 ],
 "comment_question":"Tag a friend who would say the same!",
 "publish":{"titles":["His biggest dream 😂"],"teaser":"The teacher asked about his dream. He had one very honest answer 😂","hashtags":["#ComedySketch","FunnyReels","USA"]}}
"""

    @Test
    fun skitIsRepairedAndEndsOnALaugh() {
        val p = Project(id = "t1", topic = "a kid who loves sleep", format = "fun")
        FunSkit.apply(p, JSONObject(answer))
        assertTrue(p.isFun)
        assertEquals(2, p.cast.size)
        assertTrue("bad shirt colour replaced", p.cast[1].endsWith(FunSkit.SHIRTS[1]))
        assertEquals("laugh", p.scenes.last().type)
        assertEquals("😂", p.scenes.last().emoji)
        assertTrue(p.scenes.all { it.speaker in p.cast.indices })
        assertTrue(p.scenes.all { it.pose in FunSkit.POSES })
        assertTrue(p.scenes.all { it.setting in FunSkit.SETTINGS })
        assertTrue("every line has a picture search", p.scenes.all { it.query.isNotBlank() })
        assertEquals(1, p.scenes.count { it.cut })
        assertEquals("When dreams get real 😂😂", p.header)
        assertTrue("ComedySketch" in p.hashtags)
        assertTrue(FunSkit.prompt(p).contains("TWIST"))
        // Saved and loaded again: nothing lost.
        val q = Project.fromJson(p.toJson())
        assertEquals(p.cast, q.cast); assertEquals(p.header, q.header); assertEquals("fun", q.format)
        assertEquals(p.scenes.map { it.speaker to it.pose }, q.scenes.map { it.speaker to it.pose })
    }

    @Test
    fun everyCharacterHasItsOwnVoice() {
        val p = Project(id = "t2", topic = "x", format = "fun", cast = listOf("A|male|adult|#2F80ED", "B|male|adult|#F2C94C", "C|female|kid|#EB5757"))
        val v = CastVoices.voices(p)
        assertEquals(3, v.distinct().size)
        // Dubbed tracks use voices that can speak any language.
        assertTrue(CastVoices.voices(p, multilingualOnly = true).all { it in CastVoices.MULTILINGUAL })
    }

    @Test
    fun dubHelpersKeepTimingAndLevels() {
        val src = ShortArray(48_000) { (if (it % 2 == 0) 1000 else -1000).toShort() }
        val mono = Dub.mono24k(src, 48_000, 2) // 24 000 stereo frames at 48 kHz = 0.5 s
        assertEquals(12_000, mono.size)
        val dst = ShortArray(100); Dub.place(dst, ShortArray(10) { 30000 }, 95); Dub.place(dst, ShortArray(10) { 30000 }, 95)
        assertEquals(32767.toShort(), dst[99]); assertEquals(0.toShort(), dst[94])
        val f = File.createTempFile("dub", ".wav"); Dub.writeWav(f, ShortArray(480), 48_000)
        assertEquals(44L + 960L, f.length())
    }

    @Test
    fun picturesAreClearlyVisibleBehindText() {
        // 3.31 fix: the colour wash over background pictures was 65-90 % opaque; the middle must now show the picture.
        assertTrue(ScenePainter.BACKDROP_SCRIM[1] <= 110 && ScenePainter.BACKDROP_SCRIM[2] <= 110)
        assertFalse(ScenePainter.BACKDROP_SCRIM.any { it > 200 })
    }

    @Test
    fun paintsTheSkit() {
        val p = Project(id = "t3", topic = "a kid who loves sleep", format = "fun")
        FunSkit.apply(p, JSONObject(answer))
        val words = ArrayList<Word>(); var t = 0.0
        for (s in p.scenes) { for (w in s.say.split(" ")) { words += Word(w, t, t + 0.3); t += 0.36 }; t += 0.25 }
        val timeline = Timeline(p.scenes, words, t + 0.6)
        fun photo() = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888).also { b ->
            Canvas(b).drawPaint(android.graphics.Paint().apply { shader = android.graphics.LinearGradient(0f, 0f, 540f, 960f, 0xFF6FA8DC.toInt(), 0xFFF6B26B.toInt(), android.graphics.Shader.TileMode.CLAMP) })
        }
        // Line 3 has no picture: the cartoon place card shows instead.
        val media = p.scenes.indices.filter { it != 2 }.associateWith { SceneMedia.Lazy { SceneMedia.Photo(photo()) } }
        val painter = ScenePainter(ApplicationProvider.getApplicationContext(), p.scenes, timeline, Palettes.find("electric"), "", media,
            split3d = true, skit = ScenePainter.Skit(p.header, p.cast.indices.map { FunSkit.character(p, it) }))
        val out = File("build/frames/fun").apply { mkdirs() }
        val shots = timeline.spans.map { it.start + minOf(1.3, (it.end - it.start) * 0.7) } + (timeline.spans[3].start + 0.5)
        for ((k, at) in shots.withIndex()) {
            val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp); c.scale(0.5f, 0.5f)
            painter.draw(c, at)
            File(out, "fun_$k.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // The bottom half is not blank: the characters and the place are drawn.
            // 3.32: the whole frame is the 2D cartoon; sample several columns (a close-up can fill one with a shirt).
            val colours = listOf(110, 200, 270, 340, 430).flatMap { x -> (480 until 960 step 12).map { bmp.getPixel(x, it) } }.toSet()
            assertTrue("frame $k bottom looks blank", colours.size > 6)
        }
        painter.release()
    }
}
