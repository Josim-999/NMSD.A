package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.ComedyBook
import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import com.videostudio.app.render.AudioMix
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.render.Toon2D
import com.videostudio.app.voice.CastVoices
import com.videostudio.app.voice.EdgeTts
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
import kotlin.math.abs
import kotlin.math.sqrt

/** 3.34: comedy rules (research), native skit languages, the comedy sound kit and its pictures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V334ComedyTest {
    private val arabic = """
{"title":"الواجب","header":"الواجب فين؟ 😂😂",
 "cast":[{"name":"Ahmed","gender":"male","age":"kid"},{"name":"Mona","gender":"female","age":"adult"}],
 "scenes":[
  {"say":"يا أستاذة، الكلب أكل الواجب.","type":"skit","speaker":0,"pose":"sad","setting":"classroom","emphasis":"الكلب","sfx":"violin"},
  {"say":"بس انت ما عندكش كلب!","type":"skit","speaker":1,"pose":"think","setting":"classroom","emphasis":"كلب","sfx":"gasp"},
  {"say":"عشان كده جبت واحد امبارح.","type":"skit","speaker":0,"pose":"proud","setting":"classroom","emphasis":"امبارح","sfx":"rimshot"},
  {"say":"وأكل الواجب؟","type":"skit","speaker":1,"pose":"shock","setting":"classroom","emphasis":"الواجب","sfx":"crickets"},
  {"say":"لا... أكل الكتاب كمان.","type":"skit","speaker":0,"pose":"shrug","setting":"classroom","emphasis":"الكتاب","sfx":"sting"},
  {"say":"يا ابني ده أحسن كلب في الدنيا!","type":"skit","speaker":1,"pose":"facepalm","setting":"classroom","emphasis":"كلب","sfx":"aww"},
  {"say":"ها ها ها!","type":"laugh","speaker":0,"pose":"laugh","setting":"classroom","emphasis":"ها","sfx":"applause"}
 ]}"""

    @Test
    fun promptHasComedyRulesFormatAndNativeLanguage() {
        val en = FunSkit.prompt(Project(id = "c1", topic = "monday at work", format = "fun", language = "English"))
        assertTrue(en.contains("Benign violation") && en.contains("Punch word LAST") && en.contains("THIS SKIT'S FORMAT"))
        assertTrue(en.contains("\"sfx\"") && en.contains("rimshot"))
        val es = FunSkit.prompt(Project(id = "c2", topic = "la suegra", format = "fun", language = "Spanish"))
        assertTrue(es.contains("natively in Spanish") && !es.contains("Devanagari"))
        assertTrue(FunSkit.prompt(Project(id = "c3", topic = "x", format = "fun", language = "Hindi")).contains("Devanagari"))
        // Every format is a real rule; some are the emotional ones; the pick is stable for a project.
        assertTrue(ComedyBook.FORMATS.size >= 12 && ComedyBook.FORMATS.count { it.heart } >= 2)
        val p = Project(id = "c4", topic = "the last slice of pizza", format = "fun")
        assertEquals(ComedyBook.format(p), ComedyBook.format(p))
        assertTrue((0 until 60).map { ComedyBook.format(Project(id = "id$it", topic = "t")).id }.toSet().size >= 8)
    }

    @Test
    fun everySkitLanguageHasItsOwnNaturalVoices() {
        assertTrue(ComedyBook.LANGS.size >= 10)
        for (l in ComedyBook.LANGS) {
            for (v in listOf(l.male, l.female)) assertTrue("$v", EdgeTts.longVoiceName(v).startsWith("Microsoft Server Speech"))
            if (l.code == "en" || l.code == "hi") continue
            val p = Project(id = "v-${l.code}", topic = "x", format = "fun", language = l.name)
            FunSkit.apply(p, JSONObject(arabic))
            val v = CastVoices.voices(p)
            assertEquals(l.male, v[0]); assertEquals(l.female, v[1])
        }
        assertTrue(ComedyBook.lang("ar").rtl && ComedyBook.lang("ur").rtl && !ComedyBook.lang("es").rtl)
    }

    @Test
    fun lameJokesAreSentBackForARewrite() {
        assertTrue(ComedyBook.lame(listOf("Why did the chicken cross the road?", "To get to the other side!")).isNotEmpty())
        assertTrue(ComedyBook.lame(listOf("Knock knock.", "Who's there?")).isNotEmpty())
        assertTrue(ComedyBook.lame(listOf("It's a pun, get it?")).isNotEmpty())
        assertTrue(ComedyBook.lame(listOf("I need a day off sir", "Your grandmother again?", "No sir, today is her wedding!")).isEmpty())
        val p = Project(id = "l1", topic = "x", format = "fun")
        FunSkit.apply(p, JSONObject(arabic.replace("يا أستاذة، الكلب أكل الواجب.", "Knock knock, who is there?")))
        assertTrue(FunSkit.issues(p).any { "old joke" in it })
    }

    @Test
    fun soundEffectsArePlacedAndKeptSpecial() {
        val p = Project(id = "s1", topic = "x", format = "fun", language = "Arabic")
        FunSkit.apply(p, JSONObject(arabic))
        // Never two in a row: the 2nd, 4th and 6th lines lose theirs; at most 5 in a skit.
        val sfx = p.scenes.map { it.sfx }
        assertEquals(listOf("violin", "", "rimshot", "", "sting", "", "applause"), sfx)
        val q = Project.fromJson(p.toJson()); assertEquals(sfx, q.scenes.map { it.sfx })
        val spans = p.scenes.indices.map { it * 2.0 to it * 2.0 + 1.8 }
        val snd = Toon2D.sounds(p.scenes, spans)
        assertEquals(listOf(0.0), snd.fx["violin"]); assertEquals(listOf(5.75), snd.fx["rimshot"]); assertEquals(listOf(8.0), snd.fx["sting"])
        val tw = Toon2D.twistOf(p.scenes)
        assertTrue("the music stops for the beat before the punchline", snd.silences.any { abs(it.first - (tw * 2.0 - 0.35)) < 1e-9 })
        // Crickets also stop the music for the awkward silence.
        val c = Project(id = "s2", topic = "x", format = "fun", language = "Arabic")
        FunSkit.apply(c, JSONObject(arabic.replace("\"sfx\":\"rimshot\"", "\"sfx\":\"\"").replace("\"sfx\":\"violin\"", "\"sfx\":\"\"")))
        val cs = Toon2D.sounds(c.scenes, spans)
        assertEquals(listOf(7.8), cs.fx["crickets"]); assertTrue(cs.silences.any { it.first == 7.8 })
    }

    @Test
    fun theComedySoundKitIsAudibleAndSilenceIsSilent() {
        val names = listOf("rimshot", "crickets", "gasp", "sting", "aww", "applause", "slide", "ding", "thud", "violin")
        val dur = names.size * 3.5 + 1
        val mixed = AudioMix.mix(ShortArray(24_000 * dur.toInt()), 24_000, 1, AudioMix.Plan(dur, listOf(0.0), music = false, sfx = true, seed = 3,
            fx = names.withIndex().associate { (i, n) -> n to listOf(i * 3.5 + 0.5) }))
        fun peak(from: Double, to: Double) = (((from * 48000).toInt()) until ((to * 48000).toInt())).maxOf { abs(mixed[it].toInt()) }
        for ((i, n) in names.withIndex()) {
            assertTrue("$n is audible", peak(i * 3.5 + 0.5, i * 3.5 + 2.0) > 800)
            assertTrue("$n stops", peak(i * 3.5 + 3.3, i * 3.5 + 3.9) < 300)
        }
        // The music bed drops out inside a silence window and comes back after it.
        val voice = ShortArray(24_000 * 8)
        val m = AudioMix.mix(voice, 24_000, 1, AudioMix.Plan(8.0, listOf(0.0), music = true, sfx = false, seed = 5, mood = "playful", silences = listOf(3.0 to 5.0)))
        fun rms(a: Double, b: Double): Double { val r = ((a * 48000).toInt() until (b * 48000).toInt()); return sqrt(r.sumOf { m[it].toDouble() * m[it] } / r.count()) }
        assertTrue("music before", rms(1.0, 2.5) > 300)
        assertTrue("beat of silence", rms(3.2, 4.8) < rms(1.0, 2.5) * 0.1)
        assertTrue("music after", rms(5.5, 7.5) > 300)
    }

    @Test
    fun arabicSkitWithEffectsRendersFullFrames() {
        val out = File("build/frames/toon").apply { mkdirs() }
        val p = Project(id = "r1", topic = "x", format = "fun", language = "Arabic")
        FunSkit.apply(p, JSONObject(arabic))
        // Show every effect's picture: one effect per line here.
        val looks = listOf("aww", "crickets", "ding", "applause", "thud", "gasp", "sting")
        p.scenes.forEachIndexed { i, s -> s.sfx = looks[i % looks.size] }
        val words = ArrayList<Word>(); var t = 0.0
        for (s in p.scenes) { for (w in s.say.split(" ")) { words += Word(w, t, t + 0.3); t += 0.36 }; t += 0.3 }
        val tl = Timeline(p.scenes, words, t + 0.6)
        val painter = ScenePainter(ApplicationProvider.getApplicationContext(), p.scenes, tl, Palettes.find("electric"), "", emptyMap(),
            skit = ScenePainter.Skit(p.header, p.cast.indices.map { FunSkit.character(p, it) }))
        for ((k, span) in tl.spans.withIndex()) {
            val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp); c.scale(0.5f, 0.5f)
            painter.draw(c, span.start + minOf(0.9, (span.end - span.start) * 0.6))
            File(out, "v334_${p.scenes[k].sfx}_$k.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            val colours = listOf(110, 270, 430).flatMap { x -> (0 until 960 step 16).map { bmp.getPixel(x, it) } }.toSet()
            assertTrue("frame $k blank", colours.size > 6)
        }
        painter.release()
    }
}
