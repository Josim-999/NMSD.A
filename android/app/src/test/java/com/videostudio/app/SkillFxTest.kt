package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.videostudio.app.render.SkillFx
import com.videostudio.app.render.TimedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.44: pixel bursts, shot moves and film finishes from the owner's three skill libraries. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SkillFxTest {
    @Test fun wordsPickTheirBursts() {
        assertEquals(SkillFx.Burst.COINS, SkillFx.burstFor("Billion,"))
        assertEquals(SkillFx.Burst.COINS, SkillFx.burstFor("\$400"))
        assertEquals(SkillFx.Burst.CONFETTI, SkillFx.burstFor("90%"))
        assertEquals(SkillFx.Burst.FLAME, SkillFx.burstFor("fire"))
        assertEquals(SkillFx.Burst.SMOKE, SkillFx.burstFor("exploded"))
        assertNull(SkillFx.burstFor("table"))
    }

    @Test fun cuesAreSpacedAndStayOutOfHookAndLoop() {
        val words = listOf("money", "cash", "fire", "boom", "record", "money", "grow", "secret").mapIndexed { i, w ->
            TimedWord(w, 0.5 + i * 1.3, 0.8 + i * 1.3, 0)
        }
        val cues = SkillFx.cues(words, duration = 11.0, anchorY = 1010f)
        assertTrue(cues.isNotEmpty())
        assertTrue(cues.all { it.t >= 1.0 && it.t <= 10.0 })
        assertTrue(cues.zipWithNext().all { (a, b) -> b.t - a.t >= 2.4 })
    }

    @Test fun finishFitsTheTopic() {
        assertEquals(SkillFx.Finish.NEWSREEL, SkillFx.finishFor("The ancient empire fell in one night", 1))
        assertEquals(SkillFx.Finish.BLUEPRINT, SkillFx.finishFor("This rocket engine was a patent nobody wanted", 1))
    }

    @Test fun everyEffectDrawsFastAndStaysInTheTopHalfWhenSplit() {
        val words = SkillFx.Burst.values().mapIndexed { i, b ->
            val w = when (b) { SkillFx.Burst.COINS -> "money"; SkillFx.Burst.CONFETTI -> "50%"; SkillFx.Burst.FIREWORK -> "record"
                SkillFx.Burst.POW -> "crash"; SkillFx.Burst.FLAME -> "fire"; SkillFx.Burst.SMOKE -> "bomb"
                SkillFx.Burst.LEVEL_UP -> "grow"; SkillFx.Burst.SPARKLE -> "secret" }
            TimedWord(w, 1.2 + i * 2.5, 1.5 + i * 2.5, 0)
        }
        for (script in listOf("ancient history", "hacker code", "rocket design", "money brand", "a cat", "a dog story")) {
            val fx = SkillFx.painter(words, script, 25.0, split3d = true, captionY = 1010f)
            val b = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            val t0 = System.nanoTime()
            var t = 0.0
            while (t < 25.0) { fx.drawFinish(c, t); fx.drawShots(c, t); fx.drawBursts(c, t); t += 0.1 }
            assertTrue("SkillFx too slow", (System.nanoTime() - t0) / 1e9 < 20)
            assertEquals("the 3D half stays clean", 0, b.getPixel(540, 1500))
        }
    }
}
