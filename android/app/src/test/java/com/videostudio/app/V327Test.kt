package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.ai.Logo
import com.videostudio.app.data.Scene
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

/** 3.27: a 3D character doing tasks, a logo for every company and tool, 15-20 pictures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V327Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun characterActionsFollowTheWords() {
        val cases = mapOf("Employees work at the office every day" to "char-typing", "Nobody knows why it happened" to "char-shrugging",
            "Students read books to learn" to "char-reading", "They celebrate the win" to "char-celebrating", "Detectives look for clues" to "char-detective",
            "People scroll their phone feed" to "char-phone", "Workers carry heavy packages" to "char-lifting", "The report shows the chart" to "char-presenting")
        // 3.48, owner: the cartoon people are never chosen any more; each line shows its subject instead.
        for ((w, _) in cases) assertTrue(w, !Scene3D.SHOTS[Scene3D.pick("statement", w, 3, -1)].startsWith("char-"))
    }

    @Test fun everyToolGetsItsLogo() {
        val scenes = listOf(
            Scene("Claude was released as a chatbot in March 2023.", type = "statement", text = "Claude arrives"),
            Scene("It competes with ChatGPT, Gemini and Perplexity.", type = "statement", text = "The rivals"),
            Scene("Developers use Cursor and GitHub with it.", type = "statement", text = "Coding tools"),
        )
        BrandSpotter.mark(scenes, "How does an AI agent work")
        assertEquals("Claude", scenes[0].brand)
        assertEquals("ChatGPT", scenes[1].brand)
        assertEquals(listOf("Gemini", "Perplexity"), scenes[1].brands.map { it.substringBefore('|') })
        assertEquals(listOf("Cursor", "GitHub"), (listOf(scenes[2].brand) + scenes[2].brands.map { it.substringBefore('|') }))
        val apple = listOf(Scene("Apple pie is popular in the fall.", type = "statement"))
        BrandSpotter.mark(apple, "Desserts"); assertTrue("everyday words stay safe", apple[0].brand.isBlank())
    }

    @Test fun rendersCharactersAndLogoRow() {
        val out = File("build/frames327").apply { mkdirs() }
        val s3 = Scene3D()
        for (k in 50 until 62) {
            val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val st = System.nanoTime()
            repeat(5) { c.drawColor(0xFF0A0C18.toInt()); s3.shot(c, k, 1.3 + it / 10.0, 540f, 480f, 195f, 0xFF2E7DFF.toInt(), 0xFFFFB300.toInt()) }
            println("CHAR ${Scene3D.SHOTS[k]}: ${"%.1f".format((System.nanoTime() - st) / 1e6 / 5)} ms")
            Bitmap.createScaledBitmap(bmp, 270, 240, true).let { b -> File(out, "c_%02d_%s.png".format(k, Scene3D.SHOTS[k])).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
        val icon = { n: String, col: Long -> Logo.Vector(n, "M2 2h20v20H2z", col.toInt()) }
        val scenes = listOf(Scene("It competes with ChatGPT, Gemini and Perplexity.", type = "statement", text = "The rivals", brand = "ChatGPT", domain = "chatgpt.com"),
            Scene("Workers carry heavy packages.", type = "statement", text = "Heavy work"))
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), logos = mapOf(0 to icon("ChatGPT", 0xFF10A37F)), look = look,
            motionPlan = MotionPlan(0, scenes.map { it.type }, look), split3d = true, stageLooks = listOf(StageLook(0, 0, 1, 0, 0, 0), StageLook(4, 1, 4, 1, 1, 1)),
            extraLogos = mapOf(0 to listOf(icon("Gemini", 0xFF4285F4), icon("Perplexity", 0xFF20808D))))
        for (i in scenes.indices) {
            val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
            p.draw(c, tl.spans[i].start + 1.8)
            File(out, "frame_$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        p.release()
    }
}
