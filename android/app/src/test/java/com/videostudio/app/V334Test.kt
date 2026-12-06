package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.Scene3D
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.StageLook
import com.videostudio.app.render.Story3D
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

/** 3.34: Zack D. Films style everywhere in the 3D half: studio sky, solid people, acted-out story props. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V334Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun storyPropsFollowTheWords() {
        val cases = mapOf(
            "A \$50 plushie will probably be \$40 next week" to "story-price-tag",
            "So people spend less at the checkout" to "story-cash-register",
            "Weeks later she was fired by her boss" to "story-stamp",
            "Her boss moved up the transplant list" to "story-ranked-list",
            "Only 3% of them bought a jar" to "story-crowd-percent",
            "Customers had 24 choices of jam at the large table" to "story-choices",
            "The deadline was in 30 days" to "story-calendar",
            "The store had to keep cutting prices to survive" to "story-price-tag",
            "A tiny bakery opened down the street" to "story-shop",
            "She donated a kidney to her boss" to "inside-kidney",
        )
        for ((line, name) in cases) assertEquals(line, name, Scene3D.SHOTS[Scene3D.pick("statement", line, 3, -1)])
        assertEquals(listOf(50.0, 40.0), Story3D.numbers("A \$50 plushie will be \$40"))
        assertEquals(listOf(1200.0), Story3D.numbers("It cost \$1,200"))
        assertEquals("3d-word", Scene3D.SHOTS[Scene3D.pick("statement", "Nobody expected this", 2, -1)])
    }

    @Test fun drawsEveryStoryPropAndPersonQuickly() {
        val out = File("build/frames334").apply { mkdirs() }
        val s3 = Scene3D()
        val lines = listOf("A \$50 plushie will be \$40 next week", "People spend \$84 at the checkout", "Weeks later she was fired",
            "She moved up the transplant list", "It took 30 days", "24 jars of jam against only 6", "Only 3% of them bought a jar", "The tiny bakery had a 30% sale")
        val shots = (0 until Story3D.NAMES.size).map { Scene3D.STORY + it } + listOf(Scene3D.SHOTS.indexOf("inside-kidney")) +
            (50..61).toList() + listOf(0, 2, 12, 16, 22, 33, 42)
        for (shot in shots) {
            val strip = Bitmap.createBitmap(4 * 270, 240, Bitmap.Config.ARGB_8888); val sc = Canvas(strip)
            var worst = 0.0
            s3.words = lines.getOrElse(shot - Scene3D.STORY) { "" }; s3.person = shot; s3.material = shot % 10; s3.stage = shot % 13
            run { val w = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(w); c.translate(0f, -960f); s3.shot(c, shot, 0.1, 540f, 1340f, 195f, 0, 0) } // warm-up
            for ((i, t) in listOf(0.35, 1.3, 2.1, 3.2).withIndex()) {
                val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
                c.translate(0f, -960f)
                val st = System.nanoTime()
                s3.studioSky(c, RectF(0f, 960f, 1080f, 1920f), shot, t)
                s3.shot(c, shot, t, 540f, 1340f, 195f, 0xFF2E7DFF.toInt(), 0xFFFFB300.toInt(), label = "Boss")
                worst += (System.nanoTime() - st) / 1e6 / 4 // the average frame (single frames jump when the whole suite runs in parallel)
                sc.drawBitmap(Bitmap.createScaledBitmap(bmp, 270, 240, true), i * 270f, 0f, null)
            }
            println("SHOT ${Scene3D.SHOTS[shot]}: average ${"%.1f".format(worst)} ms")
            assertTrue(Scene3D.SHOTS[shot], worst < 80)
            File(out, "%02d_%s.png".format(shot, Scene3D.SHOTS[shot])).outputStream().use { strip.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun noDarkTunnelOrWireframeInTheBottomHalf() {
        // The owner's screenshot: a wireframe thinking figure in the dark "data tunnel". Same look now: bright studio.
        val out = File("build/frames334").apply { mkdirs() }
        val scenes = listOf(Scene("Nobody knows why, and everyone is confused about it.", type = "statement", text = "Nobody knows"))
        val words = ArrayList<Word>(); var t = 0.0
        for (w in scenes[0].say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, scenes, Timeline(scenes, words, t + 0.5), Palettes.find("electric"), "", emptyMap(), look = look,
            motionPlan = MotionPlan(0, scenes.map { it.type }, look), split3d = true, stageLooks = listOf(StageLook(2, 0, 10, 0, 8, 0)))
        val bmp = Bitmap.createBitmap(540, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.5f, 0.5f)
        p.draw(c, 2.0)
        File(out, "frame_owner_screenshot_case.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        p.release()
        val px = bmp.getPixel(60, 560) // the bottom half's upper-left: studio sky, not a dark tunnel
        assertTrue("bright studio sky: ${Integer.toHexString(px)}", Color.red(px) + Color.green(px) + Color.blue(px) > 300)
    }
}
