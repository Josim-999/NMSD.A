package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Explainer3D
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.Scene3D
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.StageLook
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.33: the 3D half shows the inside of what the line talks about, Zack D. Films-style. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V333InsideTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun theLineDecidesWhichInsideView() {
        val cases = mapOf(
            "Inside a data center, thousands of servers run day and night" to "inside-data-center",
            "Every chip holds billions of transistors" to "inside-chip",
            "Your heart pumps blood through your body" to "inside-heart",
            "The brain sends signals between neurons" to "inside-brain",
            "Lithium batteries lose charge in the cold" to "inside-battery",
            "Electric cars like Tesla use a giant battery pack" to "inside-electric-car",
            "Your lungs take in oxygen with every breath" to "inside-lungs",
            "Undersea cables carry the internet across oceans" to "inside-undersea-cable",
            "SpaceX launched the rocket at dawn" to "inside-rocket",
            "The virus enters your cells" to "inside-virus-and-cell",
            "Solar panels turn sunlight into power" to "inside-solar-power",
            "ChatGPT predicts the next token" to "inside-ai-model",
            "Banks lend your deposits as loans" to "inside-bank",
            "Earthquakes start when tectonic plates move" to "inside-the-earth",
        )
        for ((line, name) in cases) assertEquals(line, name, Scene3D.SHOTS[Scene3D.pick("statement", line, 3, -1)])
        // Nothing named: still never filler (the key word in 3D), and an inside view is never forced on a line.
        assertEquals("3d-word", Scene3D.SHOTS[Scene3D.pick("statement", "Nobody expected this", 2, -1)])
        // Two scenes about data centres: the second gets a different relevant shot (never the same animation twice).
        val plan = Scene3D.planShots(listOf(Scene("Data centers use huge amounts of power", type = "statement"),
            Scene("Every data center needs servers and cooling", type = "statement"))) { false }
        assertEquals("inside-data-center", Scene3D.SHOTS[plan[0]])
        assertTrue(plan[0] != plan[1])
    }

    @Test fun drawsEveryInsideViewQuickly() {
        val out = File("build/frames333").apply { mkdirs() }
        val s3 = Scene3D()
        for (k in 0 until Explainer3D.NAMES.size) {
            val shot = Scene3D.INSIDE + k
            val strip = Bitmap.createBitmap(4 * 270, 240, Bitmap.Config.ARGB_8888)
            val sc = Canvas(strip)
            var worst = 0.0
            for ((i, t) in listOf(0.35, 1.25, 2.4, 3.6).withIndex()) {
                val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
                c.translate(0f, -960f) // the panel's real place in the 1080x1920 frame
                val st = System.nanoTime()
                s3.stage = 0
                s3.insideSky(c, RectF(0f, 960f, 1080f, 1920f), shot, t)
                s3.shot(c, shot, t, 540f, 1340f, 195f, 0xFF2E7DFF.toInt(), 0xFFFFB300.toInt())
                worst = maxOf(worst, (System.nanoTime() - st) / 1e6)
                sc.drawBitmap(Bitmap.createScaledBitmap(bmp, 270, 240, true), i * 270f, 0f, null)
            }
            println("INSIDE ${Explainer3D.NAMES[k]}: worst ${"%.1f".format(worst)} ms")
            File(out, "%02d_%s.png".format(k, Explainer3D.NAMES[k])).outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun fullFrameWithTheInsideView() {
        val out = File("build/frames333").apply { mkdirs() }
        val scenes = listOf(Scene("Inside a data center, cold air keeps thousands of servers from overheating.", type = "statement", text = "Inside a data center"))
        val words = ArrayList<Word>(); var t = 0.0
        for (w in scenes[0].say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }
        val tl = Timeline(scenes, words, t + 0.5)
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look,
            motionPlan = MotionPlan(0, scenes.map { it.type }, look), split3d = true, stageLooks = listOf(StageLook(0, 1, 0, 0, 0, 0)))
        for (at in listOf(0.4, 2.6)) {
            val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.5f, 0.5f)
            p.draw(c, at)
            File(out, "frame_datacenter_$at.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        p.release()
    }
}
