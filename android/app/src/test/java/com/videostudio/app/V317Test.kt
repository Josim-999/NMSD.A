package com.videostudio.app

import com.videostudio.app.ai.ContentGate
import com.videostudio.app.ai.JudgeMode
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.17: the audience is the judge in every video. */
class V317Test {
    @Test fun answersComeFromTheQuestionItself() {
        assertEquals("Smart move" to "Big mistake", JudgeMode.answers("Smart move or big mistake?"))
        assertEquals("Smart" to "Reckless", JudgeMode.answers("Was that smart or reckless?"))
        assertEquals("Netflix" to "The users", JudgeMode.answers("So was it Netflix or the users?"))
        assertEquals("Yes" to "No", JudgeMode.answers("Would you pay for this?"))
    }

    private fun project(vararg s: Scene) = Project(id = "t317", topic = "Netflix password sharing").apply { scenes = s.toMutableList() }

    @Test fun addsPollAndVerdictWhenTheScriptForgot() {
        val p = project(
            Scene("Netflix banned password sharing.", type = "hook", text = "Netflix ban"),
            Scene("Millions of people shared one account.", type = "photo", text = "Shared accounts"),
            Scene("Users were furious online.", type = "statement", text = "Users furious"),
            Scene("So was it greedy or fair?", type = "statement", text = "The big question"),
            Scene("Sign-ups doubled a year later.", type = "statement", text = "Sign-ups doubled"),
            Scene("Revenue rose too.", type = "statement", text = "Revenue rose"),
            Scene("So next time a rule annoys you, ask who it pays.", type = "outro", text = "Who wins?"),
        )
        p.commentQuestion = "Greedy move or smart business?"
        assertFalse(JudgeMode.hasPoll(p)); assertFalse(JudgeMode.hasVerdict(p))
        assertTrue(ContentGate.advice(p).any { it.contains("judge") })
        assertEquals(listOf("judge poll", "verdict"), JudgeMode.ensure(p))
        assertEquals("question", p.scenes[3].type); assertEquals(listOf("Greedy", "Fair"), p.scenes[3].items)
        assertEquals("Photo scenes are never turned into a poll", "photo", p.scenes[1].type)
        assertEquals(listOf("Greedy move", "Smart business"), p.scenes.last().items)
        assertEquals("Greedy move or smart business?", p.scenes.last().text)
        assertTrue(JudgeMode.advice(p).isEmpty())
    }

    @Test fun keepsWhatTheAiAlreadyWrote() {
        val p = project(
            Scene("a", type = "hook"), Scene("b", type = "statement"),
            Scene("Fair or not?", type = "question", text = "Fair or not?", items = listOf("Fair", "Unfair")),
            Scene("c", type = "statement"), Scene("d", type = "statement"),
            Scene("e", type = "outro", text = "Who wins?", items = listOf("Netflix", "Users")),
        )
        assertTrue(JudgeMode.ensure(p).isEmpty())
        assertEquals(listOf("Fair", "Unfair"), p.scenes[2].items)
    }
}

class V326EndingTest {
    @Test fun endingNeverRepeatsThePollCard() {
        val p = com.videostudio.app.data.Project(id = "t326", topic = "AI agents").apply {
            scenes = mutableListOf(
                com.videostudio.app.data.Scene("a", type = "hook", text = "Hook"),
                com.videostudio.app.data.Scene("Real reasoning or a loop?", type = "question", text = "Autonomous future or loop trap?", items = listOf("Future", "Trap")),
                com.videostudio.app.data.Scene("c", type = "statement", text = "Middle"),
                com.videostudio.app.data.Scene("So which is it?", type = "outro", text = "Autonomous future or loop trap?", items = listOf("Future", "Trap")),
            )
        }
        assertTrue(JudgeMode.distinctEnding(p))
        assertEquals("Your final verdict?", p.scenes.last().text)
        assertTrue("the content gate no longer sees a repeat", ContentGate.check(p, "test", "built-in writer").none { it.contains("repeat") })
    }
}
