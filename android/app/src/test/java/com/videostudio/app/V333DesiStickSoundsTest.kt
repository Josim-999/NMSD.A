package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import com.videostudio.app.render.AudioMix
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.render.Toon2D
import com.videostudio.app.voice.CastVoices
import com.videostudio.app.voice.Word
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.33: desi Hindi skits (SHOTS pro), stickman look and jail series (Stickman Laughs), comedy sound effects. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V333DesiStickSoundsTest {
    private val desi = """
{"title":"Please Sir Chutti De Do 😁🫣","header":"Please Sir Chutti De Do 😁🫣",
 "cast":[{"name":"Ramesh","gender":"male","age":"adult"},{"name":"Boss","gender":"male","age":"old"}],
 "scenes":[
  {"say":"सर, मुझे कल की छुट्टी चाहिए।","type":"skit","speaker":0,"pose":"talk","setting":"office","emphasis":"छुट्टी"},
  {"say":"क्यों? फिर से दादी बीमार हैं?","type":"skit","speaker":1,"pose":"think","setting":"office","emphasis":"दादी"},
  {"say":"नहीं सर, आज दादी की शादी है!","type":"skit","speaker":0,"pose":"proud","setting":"office","emphasis":"शादी"},
  {"say":"क्या?!","type":"skit","speaker":1,"pose":"shock","setting":"office","emphasis":"क्या"},
  {"say":"हा हा हा!","type":"laugh","speaker":0,"pose":"laugh","setting":"office","emphasis":"हा"}
 ],
 "publish":{"teaser":"Boss se chutti maangi... Tag your friends 😁🫣","hashtags":["comedy","desi","corporate"]}}"""

    @Test
    fun desiSkitUsesHindiVoicesAndPrompt() {
        val p = Project(id = "d1", topic = "chutti from boss", format = "fun", language = "Hindi")
        assertTrue(p.isDesi)
        assertTrue(FunSkit.prompt(p).contains("Devanagari"))
        assertTrue(!FunSkit.prompt(Project(id = "e", topic = "x", format = "fun")).contains("Devanagari"))
        FunSkit.apply(p, JSONObject(desi))
        val v = CastVoices.voices(p)
        assertEquals("hi-IN-MadhurNeural", v[0])
        assertEquals(2, v.distinct().size)
        val q = Project.fromJson(p.toJson().put("toon", "stick"))
        assertEquals("stick", q.toon); assertEquals("Hindi", q.language)
        assertTrue("jail and wedding places", "jail" in FunSkit.SETTINGS && "wedding" in FunSkit.SETTINGS)
    }

    @Test
    fun stickmenInJailAndAtAWedding() {
        val out = File("build/frames/toon").apply { mkdirs() }
        for ((setting, stick) in listOf("jail" to true, "wedding" to false, "office" to true)) {
            val p = Project(id = "s-$setting", topic = "x", format = "fun", language = "Hindi")
            FunSkit.apply(p, JSONObject(desi.replace("\"office\"", "\"$setting\"")))
            val words = ArrayList<Word>(); var t = 0.0
            for (s in p.scenes) { for (w in s.say.split(" ")) { words += Word(w, t, t + 0.3); t += 0.36 }; t += 0.3 }
            val tl = Timeline(p.scenes, words, t + 0.6)
            val painter = ScenePainter(ApplicationProvider.getApplicationContext(), p.scenes, tl, Palettes.find("electric"), "", emptyMap(),
                skit = ScenePainter.Skit(p.header, p.cast.indices.map { FunSkit.character(p, it) }, stick = stick))
            for ((k, span) in tl.spans.withIndex()) {
                val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp); c.scale(0.5f, 0.5f)
                painter.draw(c, span.start + minOf(0.9, (span.end - span.start) * 0.6))
                File(out, "v333_${setting}_$k.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
                val colours = listOf(110, 270, 430).flatMap { x -> (0 until 960 step 16).map { bmp.getPixel(x, it) } }.toSet()
                assertTrue("$setting $k blank", colours.size > 6)
            }
            painter.release()
        }
    }

    @Test
    fun comedySoundsLandOnTheRightLines() {
        val p = Project(id = "d2", topic = "x", format = "fun", language = "Hindi")
        FunSkit.apply(p, JSONObject(desi))
        val spans = p.scenes.indices.map { it * 2.0 to it * 2.0 + 1.8 }
        val snd = Toon2D.sounds(p.scenes, spans)
        assertEquals(listOf(8.0), snd.laughs)          // the laughing ending
        assertTrue(snd.boings.isNotEmpty() || snd.scratches.isNotEmpty())
        assertEquals(listOf(0.0), snd.whooshes)        // no whoosh on every line
        // The mixer makes them without failing, and they are audible.
        val silent = ShortArray(24_000 * 11)
        val mixed = AudioMix.mix(silent, 24_000, 1, AudioMix.Plan(11.0, snd.whooshes, music = false, sfx = true, seed = 1,
            boings = listOf(1.0), scratches = listOf(3.0), wahs = listOf(5.0), laughs = listOf(8.0)))
        fun peak(from: Double, to: Double) = (((from * 48000).toInt()) until ((to * 48000).toInt())).maxOf { kotlin.math.abs(mixed[it].toInt()) }
        for ((a, b) in listOf(1.0 to 1.5, 3.0 to 3.3, 5.0 to 6.5, 8.2 to 10.0)) assertTrue("sound at $a", peak(a, b) > 1000)
        assertTrue("quiet in between", peak(0.2, 0.8) < 200)
    }
}
