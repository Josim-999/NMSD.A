package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.Gemini
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.Scene3D
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.16: fast thinking levels, 3D text shot, mid-video judge poll. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V316Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun thinkingLevelsPerModelGeneration() {
        assertEquals("low", Gemini.thinkingConfig("gemini-3.8-flash", "low")!!.getString("thinkingLevel"))
        assertEquals("medium", Gemini.thinkingConfig("gemini-3.1-pro-preview", "medium")!!.getString("thinkingLevel"))
        assertEquals(512, Gemini.thinkingConfig("gemini-2.5-flash", "low")!!.getInt("thinkingBudget"))
        assertNull(Gemini.thinkingConfig("gemma-3-27b-it", "low"))
        assertNull(Gemini.thinkingConfig("gemini-3.8-flash", null))
    }

    @Test fun textShotForHookStatAndQuestion() {
        assertEquals(10, Scene3D.pick("hook", "", 0, -1))
        assertEquals(10, Scene3D.pick("stat", "73% of people", 2, 4))
        assertEquals(10, Scene3D.pick("question", "", 5, 1))
        assertEquals("3.20: no number, so the subject (people) instead of fake bars", 16, Scene3D.pick("stat", "most people", 2, -1))
        assertEquals(10, Scene3D.pick("question", "", 5, 10))
    }

    @Test fun rendersTextShotsAndJudgePoll() {
        val scenes = listOf(
            Scene("Netflix lost 200,000 subscribers in one quarter.", type = "hook", text = "Netflix shock", highlight = "Netflix"),
            Scene("That was 73 percent more than analysts expected.", type = "stat", text = "73% worse", value = "73%"),
            Scene("So was the password crackdown smart or reckless?", type = "question", text = "Smart or reckless?", items = listOf("Smart move", "Reckless")),
            Scene("A year later, sign-ups had doubled.", type = "statement", text = "Sign-ups doubled", highlight = "doubled"),
            Scene("So who was right?", type = "outro", text = "Who was right?", items = listOf("Netflix", "The users")),
        )
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val out = File("build/frames316").apply { mkdirs() }
        for ((n, split) in listOf(0 to true, 7 to true, 3 to false)) {
            val look = Look(1, 1, n)
            val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(n, scenes.map { it.type }, look), split3d = split)
            for (i in scenes.indices) {
                val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
                p.draw(c, tl.spans[i].start + 1.6)
                File(out, "f${n}_${if (split) "3d" else "flat"}_s$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                assertTrue((0 until 480 step 10).map { bmp.getPixel(135, it) }.toSet().size > 3)
            }
            p.release()
        }
        val s3 = Scene3D(); val bmp = Bitmap.createBitmap(1080, 600, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val st = System.nanoTime()
        repeat(20) { c.drawColor(0xFF000000.toInt()); s3.shot(c, 10, 1.0 + it / 30.0, 540f, 300f, 110f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), label = "73%") }
        val ms = (System.nanoTime() - st) / 1e6 / 20
        println("SHOT 3d-word: ${"%.1f".format(ms)} ms"); assertTrue(ms < 40)
    }
}
