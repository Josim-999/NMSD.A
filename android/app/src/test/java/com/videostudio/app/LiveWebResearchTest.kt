package com.videostudio.app

import com.videostudio.app.ai.WebResearch
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.52 live check (needs internet): LIVE_RESEARCH_TOPICS='a|b' gradle :app:testDebugUnitTest --tests '*LiveWebResearchTest'. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveWebResearchTest {
    @Test fun researchesRealTopics() {
        val topics = System.getenv("LIVE_RESEARCH_TOPICS").orEmpty()
        assumeTrue(topics.isNotBlank())
        for (t in topics.split("|")) {
            val start = System.currentTimeMillis()
            val notes = WebResearch().notes(t)
            println("LIVE === $t: ${(System.currentTimeMillis() - start) / 1000.0} s, ${notes.lines().size - 1} notes")
            notes.lines().forEach { println("LIVE   ${it.take(200)}") }
        }
    }
}
