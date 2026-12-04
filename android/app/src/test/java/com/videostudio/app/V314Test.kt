package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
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

/** 3.14: 14 clearly different style families, all used before any repeats. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V314Test {
    @Test fun fourteenFamiliesRotateBeforeAnyRepeat() {
        assertEquals(14, Look.BACKGROUNDS)
        val history = ArrayList<Int>(); val fams = ArrayList<Int>()
        repeat(28) { v -> val id = Look.pickFresh(v * 131, history, "mix"); fams += Look.family(id); history.add(0, id) }
        // Every 14 videos use all 14 families (Settings remembers the last 16 looks).
        for (start in 0..(28 - 14)) assertEquals(fams.subList(start, start + 14).toString(), 14, fams.subList(start, start + 14).toSet().size)
    }

    @Test fun rendersEveryFamily() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val scenes = listOf(
            Scene("You might be paying for three AI apps and using only one of them.", type = "hook", text = "Paying for three AIs?", emoji = "💸"),
            Scene("Most people forget the free trial they started last month.", type = "statement", text = "The forgotten free trial", highlight = "free trial"),
            Scene("Here is what to cancel first today, before the next bill arrives.", type = "list", text = "Cancel first", items = listOf("Unused apps", "Duplicate plans", "Old trials")),
        )
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val out = File("build/frames314").apply { mkdirs() }
        for (fam in 0 until Look.BACKGROUNDS) {
            val look = Look(fam % 4, fam % 4, fam)
            val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(fam, scenes.map { it.type }, look))
            for ((k, at) in listOf(tl.spans[1].start + 1.2, tl.spans[2].start + 2.0).withIndex()) {
                val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
                p.draw(c, at)
                File(out, "f%02d_%d.png".format(fam, k)).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                assertTrue("family $fam drew something", (0 until 480 step 10).map { bmp.getPixel(135, it) }.toSet().size > 3)
            }
            p.release()
        }
    }
}
