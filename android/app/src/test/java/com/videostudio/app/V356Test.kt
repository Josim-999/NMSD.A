package com.videostudio.app

import com.videostudio.app.ai.ContentGate
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.56: a missing full stop or a card ending on "and" is put right with no AI; real problems still stop the video. */
class V356Test {
    private fun p(vararg s: Scene) = Project(id = "x", topic = "Facebook Page Secrets").also { it.scenes = s.toMutableList(); it.writer = "Pollinations" }

    @Test fun ownersScriptWithNoFullStopsPasses() {
        val p = p(Scene(say = "Your Facebook Page reaches only two percent of followers"), Scene(say = "Will Facebook change again", type = "question", text = "Will Facebook change again?"),
            Scene(say = "Check your page insights today"))
        assertTrue(ContentGate.check(p).single().contains("last line is cut off"))
        ContentGate.tidy(p)
        assertEquals(listOf("Your Facebook Page reaches only two percent of followers.", "Will Facebook change again?", "Check your page insights today."), p.scenes.map { it.say })
        assertEquals(emptyList<String>(), ContentGate.check(p))
        assertEquals("nothing left to change", 0, ContentGate.tidy(p))
    }

    @Test fun cardsAreFinishedButNeverBroken() {
        fun card(t: String) = p(Scene(say = "One.", text = t)).also { ContentGate.tidy(it) }.scenes[0].text
        assertEquals("Reach is falling", card("Reach is falling and the"))
        assertEquals("Three hidden settings", card("Three hidden settings:"))
        assertEquals("Turn it on", card("Turn it on"))
        assertEquals("Your Page is losing reach", card("Your Page is losing reach, and almost nobody at Facebook will tell you why"))
        assertEquals("He said \"stop.\"", p(Scene(say = "He said \"stop.\"")).also { ContentGate.tidy(it) }.scenes[0].say)
    }

    @Test fun realProblemsStillStop() {
        val p = p(Scene(say = "Facebook changed."), Scene(say = "It has 77 rules."), Scene(say = "And that is exactly why"))
        ContentGate.tidy(p)
        val issues = ContentGate.check(p).joinToString()
        assertTrue(issues.contains("last line is cut off") && issues.contains("Numbers without any research"))
    }
}
