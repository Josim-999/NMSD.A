package com.videostudio.app

import com.videostudio.app.ai.ContentGate
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 3.19: locked script speed and scripts that finish when the app is closed. */
class V319Test {
    @Test fun repeatsRemovedInstantlyButNeverTheJudgePoll() {
        val poll = Scene("Was it fair or greedy for the people who paid?", type = "question", text = "Fair or greedy?", items = listOf("Fair", "Greedy"))
        val p = Project(id = "r", topic = "Netflix").apply { scenes = mutableListOf(
            Scene("Netflix shocked everyone.", type = "hook"),
            Scene("Was it fair or greedy for the people who paid?", type = "statement", text = "Fair or greedy?"),
            Scene("Millions of accounts were shared.", type = "statement", text = "Shared accounts"),
            poll,
            Scene("Sign-ups doubled in a year.", type = "statement", text = "Sign-ups doubled"),
            Scene("Who was right?", type = "outro", text = "Who was right?", items = listOf("Netflix", "Users")),
        ) }
        assertEquals(1, ContentGate.dropRepeats(p))
        assertTrue("the poll stays", p.scenes.contains(poll))
        assertTrue(ContentGate.check(p).none { it.contains("repeat") })
        assertEquals("hook and outro stay", listOf("hook", "outro"), listOf(p.scenes.first().type, p.scenes.last().type))
    }

    @Test fun speedRulesStayInTheCode() {
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("Gemini studio before Claude", pipeline.indexOf("studios += GeminiStudio(") in 0 until pipeline.indexOf("studios += ClaudeStudio("))
        assertTrue(pipeline.contains("const val LENGTH_TOLERANCE = 0.9") && pipeline.contains("const val STUDIO_EDIT_BUDGET_MS = 60_000L"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/GeminiStudio.kt").readText().contains("callTimeoutSec = 60"))
        val jobs = File("src/main/java/com/videostudio/app/work/Jobs.kt").readText()
        assertTrue("script resume guard", jobs.contains("BackgroundJob.scheduleResume(context, projectId)"))
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("REQUEST_IGNORE_BATTERY_OPTIMIZATIONS"))
    }
}
