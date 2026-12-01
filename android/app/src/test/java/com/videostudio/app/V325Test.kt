package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.StageLooks
import com.videostudio.app.render.StageLooks.Mood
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

/** 3.25: 2,048 named 3D styles, each used at the moment it fits. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V325Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val video = listOf(
        Scene("Netflix lost a million users in one month.", type = "hook", text = "Netflix shock"),
        Scene("That was 4 percent of its base.", type = "stat", text = "4% gone", value = "4%"),
        Scene("Its AI recommendation model got the blame.", type = "statement", text = "Blame the AI"),
        Scene("Then the stock crashed and layoffs followed.", type = "statement", text = "Stock crash"),
        Scene("Was cutting staff smart or reckless?", type = "question", text = "Smart or reckless?", items = listOf("Smart", "Reckless")),
        Scene("A year later, sign-ups doubled to a record.", type = "statement", text = "Record sign-ups"),
        Scene("Families now share one plan at home.", type = "statement", text = "Families share"),
        Scene("So who was right?", type = "outro", text = "Who was right?", items = listOf("Netflix", "Users")),
    )

    @Test fun eachMomentGetsAFittingStyle() {
        assertTrue("2,048 general styles, 5,200 with the AI/tech ones", StageLooks.STYLES >= 2048)
        val moods = video.mapIndexed { i, s -> StageLooks.mood(s, i, video.lastIndex) }
        assertEquals(listOf(Mood.HOOK, Mood.NUMBERS, Mood.TECH, Mood.BAD, Mood.JUDGE, Mood.GOOD, Mood.ORGANIC, Mood.ENDING), moods)
        val plan = StageLooks.plan(video, 11L)
        assertTrue("hook: bold", plan[0].material in listOf(7, 3, 5, 0) && plan[0].camera in listOf(4, 1, 7))
        assertTrue("bad news: noir, moonlight or fire light", plan[3].light in listOf(6, 2, 7))
        assertTrue("good news: warm light", plan[5].light in listOf(1, 4, 5))
        assertTrue("AI: hologram, wireframe, neon, glass, chrome, glitch or x-ray", plan[2].material in listOf(5, 2, 7, 1, 3, 8, 9))
        for (i in 1 until plan.size) assertTrue(plan[i].light != plan[i - 1].light && plan[i].material != plan[i - 1].material)
        assertEquals(plan.size, plan.map { it.style }.toSet().size)
    }

    @Test fun rendersAVideoOfMoments() {
        val words = ArrayList<Word>(); var t = 0.0
        for (s in video) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(video, words, t)
        val out = File("build/frames325").apply { mkdirs() }
        val look = Look(1, 1, 0)
        val p = ScenePainter(ctx, video, tl, Palettes.find("electric"), "", emptyMap(), look = look, motionPlan = MotionPlan(0, video.map { it.type }, look), split3d = true)
        for (i in video.indices) {
            val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
            p.draw(c, tl.spans[i].start + 1.5)
            File(out, "m$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        p.release()
        StageLooks.plan(video, video.joinToString { it.say }.hashCode().toLong()).forEachIndexed { i, l -> println("LOOK $i: $l") }
    }
}

class V325NoRepeatTest {
    @Test fun noAnimationTwiceInAVideo() {
        val s = listOf(
            com.videostudio.app.data.Scene("Netflix and Nvidia both grew.", type = "hook", text = "Two giants", brand = "Netflix"),
            com.videostudio.app.data.Scene("Revenue rose 40 percent.", type = "stat", text = "40%", value = "40%"),
            com.videostudio.app.data.Scene("Profit hit 12 billion.", type = "stat", text = "12B", value = "12"),
            com.videostudio.app.data.Scene("Users hit 300 million.", type = "stat", text = "300M", value = "300"),
            com.videostudio.app.data.Scene("Nvidia's chips power it.", type = "statement", text = "Chips", brand = "Nvidia"),
            com.videostudio.app.data.Scene("AI is everywhere.", type = "statement", text = "AI"),
            com.videostudio.app.data.Scene("AI changes jobs.", type = "statement", text = "AI jobs"),
            com.videostudio.app.data.Scene("She smiled.", type = "statement", text = "Smile"),
            com.videostudio.app.data.Scene("He walked away.", type = "statement", text = "Walk"),
            com.videostudio.app.data.Scene("Smart or reckless?", type = "question", text = "Smart or reckless?", items = listOf("Smart", "Reckless")),
            com.videostudio.app.data.Scene("So who was right?", type = "outro", text = "Who was right?", items = listOf("A", "B")),
        )
        val plan = com.videostudio.app.render.Scene3D.planShots(s) { s[it].brand.isNotBlank() }
        val names = plan.map { com.videostudio.app.render.Scene3D.SHOTS[it] }
        org.junit.Assert.assertEquals("every scene a different animation: $names", s.size, plan.toSet().size)
        org.junit.Assert.assertEquals("scales", names[9])
        org.junit.Assert.assertEquals("logo-coin", names[0])
    }
}
