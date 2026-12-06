package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.Scene3D
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.15: 3D split screen and the viewer-as-judge ending. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V315Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun shotsFitTheSceneAndNeverRepeatBackToBack() {
        assertEquals(4, Scene3D.pick("chart", "", 3, -1))
        assertEquals(5, Scene3D.pick("list", "", 3, -1))
        assertEquals(2, Scene3D.pick("statement", "You pay 20 dollars a month for it", 3, -1))
        assertTrue("3.21: AI lines get a specific AI shot", Scene3D.SHOTS[Scene3D.pick("statement", "The AI model runs on a server", 3, -1)] in setOf("neural-net", "server-racks", "inside-ai-model", "inside-data-center"))
        assertEquals(1, Scene3D.pick("statement", "Everything moved online to the internet", 3, -1))
        var prev = -1
        for (w in listOf("You pay more", "Prices went up again", "The bank charged a fee")) { val k = Scene3D.pick("statement", w, 0, prev); assertTrue("3.20: a subject shot never repeats back to back", k != prev || k == 10); prev = k }
    }

    @Test fun rendersSplitScreenEveryShotAndVerdict() {
        val scenes = (0 until 10).map { i -> Scene("Scene number ${i + 1} keeps the same story moving for the viewer today.", type = "statement", text = "Story beat ${i + 1}", highlight = "beat") } +
            Scene("So was it smart or a mistake? You decide.", type = "outro", text = "Smart move or big mistake?", items = listOf("Smart move", "Big mistake"))
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val out = File("build/frames315").apply { mkdirs() }
        for (fam in listOf(0, 7, 11)) {
            val look = Look(1, 1, fam)
            val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(fam, scenes.map { it.type }, look), split3d = true)
            for (i in scenes.indices) {
                val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
                p.draw(c, tl.spans[i].start + 1.6)
                File(out, "f${fam}_s%02d.png".format(i)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                assertTrue((0 until 480 step 10).map { bmp.getPixel(135, it) }.toSet().size > 3)
            }
            p.release()
        }
        // Every one of the 10 shots draws, and a 3D frame stays fast.
        val s3 = Scene3D()
        val bmp = Bitmap.createBitmap(1080, 600, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        for (k in Scene3D.SHOTS.indices) {
            val st = System.nanoTime()
            repeat(10) { c.drawColor(0xFF000000.toInt()); s3.shot(c, k, 1.5 + it / 30.0, 540f, 300f, 110f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), listOf(3.0, 6.0, 4.0, 8.0), 4) }
            val ms = (System.nanoTime() - st) / 1e6 / 10
            println("SHOT ${Scene3D.SHOTS[k]}: ${"%.1f".format(ms)} ms")
            assertTrue("${Scene3D.SHOTS[k]} too slow: $ms ms", ms < 40)
        }
    }
}
