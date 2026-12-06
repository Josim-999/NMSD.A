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
import com.videostudio.app.render.StageLook
import com.videostudio.app.render.StageLooks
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

/** 3.24: 50 subjects x 3,072 looks, nothing repeated back to back or from recent videos; latest-AI examples. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V324Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun looksNeverRepeat() {
        assertTrue("3.25: thousands of styles x 8 cameras x 6 entrances", StageLooks.TOTAL >= 98304); assertTrue("50 subjects in 3.24, 62 with the 3.27 characters", Scene3D.SHOTS.size >= 62)
        val plan = StageLooks.plan(16, 7L)
        assertEquals("every look in a video is new", 16, plan.map { it.key }.toSet().size)
        for (i in 1 until plan.size) { val a = plan[i - 1]; val b = plan[i]
            assertTrue("$a / $b", a.material != b.material && a.camera != b.camera && a.stage != b.stage && a.entrance != b.entrance) }
        val next = StageLooks.plan(16, 8L, plan.map { it.key })
        assertTrue("the next video avoids the last one's looks", next.none { it.key in plan.map { p -> p.key } })
    }

    @Test fun newSubjectsFollowTheWords() {
        val cases = mapOf("Your brain forgets most memories" to "brain", "Her heart and blood pressure" to "heart", "Self-driving cars on the road" to "car",
            "Flights and airlines got cheaper" to "airplane", "Rent and housing prices" to "house",
            "Every email in your inbox" to "envelope", "Pin the location on a map" to "map-pin", "Insurance and protection" to "shield-check")
        for ((w, s) in cases) { val got = Scene3D.SHOTS[Scene3D.pick("statement", w, 3, -1)]; assertTrue("$w: $got", subjectOrInside(w, s, got)) }
        assertTrue("a win: the trophy or (3.27) the celebrating character", Scene3D.SHOTS[Scene3D.pick("statement", "She won the award", 3, -1)] in setOf("trophy", "char-celebrating"))
    }

    @Test fun rendersSubjectsMaterialsStages() {
        val out = File("build/frames324").apply { mkdirs() }
        val s3 = Scene3D()
        for (k in 38 until 50) {
            val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val st = System.nanoTime()
            repeat(5) { c.drawColor(0xFF0A0C18.toInt()); s3.shot(c, k, 1.6 + it / 10.0, 540f, 480f, 195f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), listOf(45.0, 30.0, 25.0)) }
            val ms = (System.nanoTime() - st) / 1e6 / 5; println("SHOT ${Scene3D.SHOTS[k]}: ${"%.1f".format(ms)} ms"); assertTrue(ms < 40)
            Bitmap.createScaledBitmap(bmp, 270, 240, true).let { b -> File(out, "shot_%02d_%s.png".format(k, Scene3D.SHOTS[k])).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        for (m in 0 until 8) {
            s3.material = m
            val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val st = System.nanoTime()
            repeat(5) { c.drawColor(0xFF0A0C18.toInt()); s3.shot(c, 26, 1.6, 540f, 480f, 195f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt()) }
            println("MATERIAL ${StageLooks.MATERIALS[m]}: ${"%.1f".format((System.nanoTime() - st) / 1e6 / 5)} ms")
            Bitmap.createScaledBitmap(bmp, 270, 240, true).let { b -> File(out, "mat_${m}_${StageLooks.MATERIALS[m]}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        s3.material = 0
        // Full frames: one scene per stage, each with a different material, camera and entrance.
        val scenes = (0 until 8).map { Scene("Robots and AI chips are changing work number ${it + 1}.", type = "statement", text = "Change ${it + 1}") }
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val looks = (0 until 8).map { StageLook(it, (it + 3) % 8, it, it % 6) }
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(0, scenes.map { it.type }, look), split3d = true, stageLooks = looks)
        for (i in scenes.indices) {
            val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val st = System.nanoTime(); p.draw(c, tl.spans[i].start + 1.5); val ms = (System.nanoTime() - st) / 1e6
            println("FRAME stage ${StageLooks.STAGES[i]} / ${StageLooks.MATERIALS[i]}: ${"%.1f".format(ms)} ms")
            Bitmap.createScaledBitmap(bmp, 270, 480, true).let { b -> File(out, "frame_$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        p.release()
    }

    @Test fun latestAiRule() {
        val prompts = File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText()
        assertTrue(prompts.contains("Latest AI only:") && prompts.contains("newest model or version as of today (at most two"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/ClaudeStudio.kt").readText().contains("LATEST AI:"))
    }
}
