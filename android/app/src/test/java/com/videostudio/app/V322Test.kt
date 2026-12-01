package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.Scene3D
import com.videostudio.app.render.SceneMedia
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.Word
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.22: real 3D-rendered clips (Zach D Films-style) in the bottom half, cinematic built-in 3D otherwise. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V322Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun exactShotsNeverGetAClipSearch() {
        for (k in listOf(4, 5, 10, 11, 21)) assertFalse(Scene3D.SHOTS[k], k in Scene3D.STAGE_SEARCH)
        assertEquals("neural network", Scene3D.STAGE_SEARCH[22]); assertEquals("microchip", Scene3D.STAGE_SEARCH[23])
        val scenes = listOf(Scene("Nvidia chips power AI.", type = "statement"), Scene("Data centers use power.", type = "statement"))
        val a = Scene3D.planShots(scenes) { false }; val b = Scene3D.planShots(scenes) { false }
        assertTrue("the pipeline and every painter make the same plan", a.contentEquals(b))
    }

    /** A stand-in for a decoded 3D clip: 12 landscape frames with moving shapes. */
    private fun fakeClip(): SceneMedia.Clip {
        val frames = (0 until 12).map { k ->
            val b = Bitmap.createBitmap(960, 540, Bitmap.Config.RGB_565); val c = Canvas(b)
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(0f, 0f, 960f, 540f, Color.rgb(20, 40, 90), Color.rgb(200, 120, 40), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 960f, 540f, p)
            p.shader = null; p.color = Color.WHITE; c.drawCircle(300f + k * 30f, 270f, 120f, p)
            p.color = Color.rgb(0, 229, 255); c.drawRect(600f, 150f - k * 5, 780f, 390f, p)
            b
        }
        val ctor = SceneMedia.Clip::class.java.getDeclaredConstructor(List::class.java); ctor.isAccessible = true
        return ctor.newInstance(frames)
    }

    @Test fun rendersClipAndCinematic3d() {
        val scenes = listOf(
            Scene("Nvidia GPUs and chips power every AI model.", type = "statement", text = "The chip race", highlight = "chips"),
            Scene("Training a model takes months of deep learning.", type = "statement", text = "Months of training", highlight = "training"),
            Scene("Huge data centers full of servers run it.", type = "statement", text = "Data centers", highlight = "servers"),
        )
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val out = File("build/frames322").apply { mkdirs() }
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(0, scenes.map { it.type }, look),
            split3d = true, stage = mapOf(1 to SceneMedia.Lazy { fakeClip() }))
        for (i in scenes.indices) {
            val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
            p.draw(c, tl.spans[i].start + 1.6)
            File(out, "s$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            assertTrue((0 until 480 step 10).map { bmp.getPixel(135, it) }.toSet().size > 3)
        }
        p.release()
    }

    @Test fun wiredAndOnByDefault() {
        val settings = com.videostudio.app.data.Settings(ctx)
        assertTrue(settings.stageClips)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("finder.pixabayVideo(subject, f, seconds, animation = true)") && pipeline.contains("fits(mid, \"\$subject (3D animation)\", scene.say)"))
        assertTrue("decoded before rendering, memory capped", pipeline.contains("maxWidth = 960, maxHeight = 960"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/MediaFinder.kt").readText().contains("\"video_type\" to \"animation\""))
    }
}
