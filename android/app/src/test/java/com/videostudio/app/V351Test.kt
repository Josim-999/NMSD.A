package com.videostudio.app

import com.videostudio.app.ai.BackupAi
import com.videostudio.app.ai.GeminiReply
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 3.51: best of 3 free scripts — the highest playbook score wins, a lone answer is always used. */
class V351Test {
    private fun r(text: String) = GeminiReply(text, emptyList(), "m-$text")

    @Test fun highestScoreWins() {
        val best = BackupAi.pickBest(listOf(r("60"), r("92"), r("75")), { it.toInt() })
        assertEquals("92", best?.text)
    }

    @Test fun tieKeepsTheFirstAndLoneAnswerIsUsed() {
        assertEquals("a", BackupAi.pickBest(listOf(r("a"), r("b")), { 80 })?.text)
        assertEquals("x", BackupAi.pickBest(listOf(r("x")), { -1 })?.text)
        assertNull(BackupAi.pickBest(emptyList(), { 1 }))
    }

    @Test fun aBrokenScorerNeverLosesTheScript() {
        assertEquals("ok", BackupAi.pickBest(listOf(r("ok"), r("bad")), { if (it == "bad") error("x") else 50 })?.text)
    }
}
