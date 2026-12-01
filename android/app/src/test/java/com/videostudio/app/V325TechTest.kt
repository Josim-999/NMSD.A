package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.StageLook
import com.videostudio.app.render.StageLooks
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.Word
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.25: AI, tech and ICT styles (glitch, x-ray, circuit board, code rain, data tunnel, HUD rings, blueprint, cyber light). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V325TechTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun techStylesRenderAndTechScenesUseThem() {
        assertTrue(StageLooks.STYLES >= 5200)
        val scenes = listOf("The AI model learns from data.", "Nvidia chips run the servers.", "Code is written by software agents.",
            "The cloud stores your data.", "Robots use computer vision.", "Quantum computers break crypto.").map { Scene(it, type = "statement", text = it.split(" ").take(2).joinToString(" ")) }
        val plan = StageLooks.plan(scenes, 5L)
        assertTrue("tech scenes mostly get tech stages: $plan", plan.count { it.stage in 7..12 || it.stage == 2 } >= 4)
        val looks = listOf(StageLook(8, 0, 8, 0, 8, 0), StageLook(9, 1, 9, 1, 9, 1), StageLook(5, 2, 10, 2, 8, 2), StageLook(2, 3, 11, 3, 9, 3), StageLook(3, 4, 12, 4, 8, 0), StageLook(7, 5, 9, 5, 9, 1))
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val out = File("build/frames325tech").apply { mkdirs() }
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(0, scenes.map { it.type }, look), split3d = true, stageLooks = looks)
        for (i in scenes.indices) {
            val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val st = System.nanoTime(); p.draw(c, tl.spans[i].start + 1.5); println("TECH ${looks[i]}: ${"%.0f".format((System.nanoTime() - st) / 1e6)} ms")
            Bitmap.createScaledBitmap(bmp, 270, 480, true).let { b -> File(out, "t$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        p.release()
    }
}
