package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.Logo
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.Scene3D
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

/** 3.20: exact half/half split, 3D picked only from what each scene says. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V320Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun shotFollowsTheWords() {
        val cases = mapOf(
            "Netflix charged an extra fee of 8 dollars" to "coins",
            "Your phone shows the app on the screen" to "phone",
            "Millions of users and households shared one account" to "people",
            "Sign-ups doubled and hit a record" to "trend-up",
            "The stock fell and profits declined" to "trend-down",
            "It took two years later to change" to "clock",
            "The password crackdown blocked sharing" to "padlock",
            "The company opened a new office in the city" to "skyline",
            "It was a genius idea" to "lightbulb",
            "SpaceX will launch the rocket" to "rocket",
            "The internet and every online network" to "network",
            "Across the world, every country" to "globe",
        )
        for ((words, shot) in cases) { val got = Scene3D.SHOTS[Scene3D.pick("statement", words, 3, -1)]; assertTrue("$words: $got", subjectOrInside(words, shot, got)) }
        assertEquals("logo-coin", Scene3D.SHOTS[Scene3D.pick("statement", "Netflix", 1, -1, hasLogo = true)])
        assertEquals("unknown subject: the scene's own key word in 3D, never a random shape", "3d-word", Scene3D.SHOTS[Scene3D.pick("statement", "Then everything went quiet", 3, -1)])
        assertEquals("scales", Scene3D.SHOTS[Scene3D.pick("outro", "Who was right?", 7, 10, judge = true)])
        assertFalse("\"said\" is not \"ai\"", Scene3D.matches("he said it").contains(1))
        val torusOnlyWhenRelevant = listOf("plain words here", "Nobody expected this", "The end").map { Scene3D.pick("statement", it, 0, -1) }
        assertTrue(torusOnlyWhenRelevant.none { Scene3D.SHOTS[it] in setOf("torus", "gyroscope", "crystal", "orbit-cubes") })
    }

    @Test fun rendersHalfAndHalf() {
        val netflix = Logo.Vector("Netflix", "M5.398 0v.006c3.028 8.556 5.37 15.175 8.348 23.596 2.344.058 4.85.398 4.854.398-2.8-7.924-5.923-16.747-8.487-24zm8.489 0v9.63L18.6 22.951c-.043-7.86-.004-15.913.002-22.95zM5.398 1.05V24c1.873-.225 2.81-.312 4.715-.398v-9.22z", 0xFFE50914.toInt())
        val scenes = listOf(
            Scene("Netflix banned password sharing in 2023.", type = "hook", text = "Netflix ban", highlight = "Netflix", brand = "Netflix", domain = "netflix.com"),
            Scene("Over 100 million households were sharing accounts.", type = "statement", text = "100M sharing", highlight = "households"),
            Scene("Sharing now costs 7.99 dollars extra.", type = "stat", text = "Extra fee", value = "\$7.99"),
            Scene("Users said they would cancel their phone apps.", type = "statement", text = "Cancel threats", highlight = "cancel"),
            Scene("Was the crackdown smart or greedy?", type = "question", text = "Smart or greedy?", items = listOf("Smart", "Greedy")),
            Scene("Instead, sign-ups doubled to a record.", type = "statement", text = "Sign-ups doubled", highlight = "doubled"),
            Scene("A year later the idea looked genius.", type = "statement", text = "Genius move", highlight = "genius"),
            Scene("So who was right?", type = "outro", text = "Who was right?", items = listOf("Netflix", "The users")),
        )
        val words = ArrayList<Word>(); var t = 0.0
        for (s in scenes) { for (w in s.say.split(" ")) { words.add(Word(w, t, t + 0.3)); t += 0.36 }; t += 0.25 }
        val tl = Timeline(scenes, words, t)
        val out = File("build/frames320").apply { mkdirs() }
        for (fam in listOf(0, 11)) {
            val look = Look(1, 1, fam)
            val p = ScenePainter(ctx, scenes, tl, Palettes.find("electric"), "", emptyMap(), logos = mapOf(0 to netflix), look = look,
                motionPlan = MotionPlan(fam, scenes.map { it.type }, look), split3d = true)
            for (i in scenes.indices) {
                val bmp = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); c.scale(0.25f, 0.25f)
                p.draw(c, tl.spans[i].start + 1.7)
                File(out, "f${fam}_s$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                assertTrue((0 until 480 step 10).map { bmp.getPixel(135, it) }.toSet().size > 3)
            }
            p.release()
        }
        val s3 = Scene3D(); val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        for (k in 11 until Scene3D.SHOTS.size) {
            // Warm-up frame first (3.35): only steady drawing speed is timed, so a busy test machine cannot fail it.
            s3.shot(c, k, 1.4, 540f, 480f, 175f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), listOf(3.0, 5.0))
            val st = System.nanoTime()
            repeat(10) { c.drawColor(0xFF000000.toInt()); s3.shot(c, k, 1.5 + it / 30.0, 540f, 480f, 175f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), listOf(3.0, 5.0)) }
            val ms = (System.nanoTime() - st) / 1e6 / 10
            println("SHOT ${Scene3D.SHOTS[k]}: ${"%.1f".format(ms)} ms"); assertTrue(ms < 40)
            val one = Bitmap.createBitmap(270, 240, Bitmap.Config.ARGB_8888); val c1 = Canvas(one); c1.scale(0.25f, 0.25f); c1.drawColor(0xFF0A0C18.toInt())
            s3.shot(c1, k, 1.6, 540f, 480f, 175f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt(), listOf(3.0, 5.0))
            File(out, "shot_%02d_%s.png".format(k, Scene3D.SHOTS[k])).outputStream().use { one.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

/** 3.33: a line naming a subject with an inside view gets that view first; the old subject shot stays in the line's matches for later scenes. */
internal fun subjectOrInside(words: String, expected: String, got: String): Boolean =
    got == expected || ((got.startsWith("inside-") || got.startsWith("story-")) && com.videostudio.app.render.Scene3D.matches(words).any { com.videostudio.app.render.Scene3D.SHOTS[it] == expected })
