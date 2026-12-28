package com.videostudio.app

import com.videostudio.app.ai.ContentGate
import com.videostudio.app.ai.MediaFinder
import com.videostudio.app.ai.TopicFocus
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.57: one video, one topic. The headlines are the real ones the search returned for the owner's topics. */
class V357Test {
    private fun p(topic: String, vararg says: String) = Project(id = "x", topic = topic).also { p ->
        p.scenes = says.map { Scene(say = it) }.toMutableList(); p.writer = "Pollinations"
    }

    @Test fun subjectWords() {
        assertEquals(listOf("facebook", "page"), TopicFocus.subjectWords("Facebook Page Secrets"))
        assertEquals(listOf("cv", "resume"), TopicFocus.subjectWords("CV vs Resume: The Shocking Difference"))
        assertEquals(listOf("honey", "spoils"), TopicFocus.subjectWords("Why honey never spoils"))
        assertTrue(TopicFocus.subjectWords("What Is The Future").isNotEmpty())
    }

    @Test fun otherStoriesNeverReachTheWriter() {
        val t = "Facebook Page Secrets"
        listOf("A Company's Facebook Snooping Didn't Prevent Critical Trade Secrets Injunction (Legal 500, 3 Dec 2026)",
            "Breaking News: Apple sued OpenAI, accusing the company of stealing secrets (Facebook, 3 Dec 2026)",
            "Hong Kong's gossipy Facebook pages disappear following arrests (Rest of World, 1 Jan 2024)",
            "Scammers tricked me with fake podcast offer (BBC, 1 Jan 2026)").forEach { assertFalse(it, TopicFocus.about(it, t)) }
        assertTrue(TopicFocus.about("2025 Facebook algorithm: Tips and expert secrets to succeed (Hootsuite Blog, 1 Jan 2025)", t))
        assertFalse(TopicFocus.about("Man who used AI to apply to 1,000 jobs while he was sleeping wakes up to shocking results (UNILAD)", "CV vs Resume: The Shocking Difference"))
        assertTrue("accents", TopicFocus.about("How to Write a Fashion R\u00e9sum\u00e9 (Vogue)", "CV vs Resume: The Shocking Difference"))
        assertTrue(TopicFocus.about("Ten Wild Facts About Octopuses: They Have Three Hearts (Smithsonian)", "octopuses have three hearts"))
        assertTrue(TopicFocus.about("Octopus study surprises scientists (BBC, 20 Dec 2026)", "why octopuses have three hearts"))
        assertFalse(TopicFocus.about("Modder uses ChatGPT and Codex to unlock hidden features on an MSI QD-OLED (MLQ.ai, 27 Dec 2026)", "ChatGPT hidden features"))
        assertTrue(TopicFocus.about("10 ways to use ChatGPT to plan your day (Forbes)", "ChatGPT hidden features"))
        assertTrue("a topic about a lawsuit keeps lawsuits", TopicFocus.about("Musicians sue Suno over AI music (NPR)", "The Suno lawsuit"))
        assertTrue("other alphabets are not judged", TopicFocus.about("Anything", "\u09ab\u09c7\u09b8\u09ac\u09c1\u0995"))
    }

    @Test fun aSideStoryIsCut() {
        val p = p("Octopuses have three hearts", "Octopuses have three hearts.", "Two hearts push blood through the gills.",
            "The third heart feeds the body.", "Last year Tesla opened a factory in Texas.", "They hired workers fast.",
            "Swimming stops that third heart.", "So octopuses crawl instead.", "Their blood is blue from copper.", "Would you swap one heart for three?")
        assertEquals(listOf("Last year Tesla opened a factory in Texas.", "They hired workers fast."), TopicFocus.dropSideStories(p))
        assertEquals(7, p.scenes.size)
        assertEquals("nothing more to cut", emptyList<String>(), TopicFocus.dropSideStories(p))
        assertEquals(emptyList<String>(), ContentGate.check(p))
    }

    @Test fun aSingleStoryStaysWhole() {
        // Named people, places and plain bridging lines that belong to the topic all stay.
        val p = p("Why honey never spoils", "Honey never spoils.", "Archaeologists opened an Egyptian tomb.", "Inside the tomb sat sealed honey jars.",
            "But here is the part nobody mentions.", "Bees fan water out with their wings.", "Bacteria need that water to grow.",
            "Professor Harris tested the jars at Davis.", "They were still sweet.", "So keep your honey jar closed.")
        assertEquals(emptyList<String>(), TopicFocus.dropSideStories(p))
        assertEquals(9, p.scenes.size)
        val short = p("Octopuses have three hearts", "Octopuses have three hearts.", "Tesla opened a factory in Texas.", "Boeing built a jet in Seattle.",
            "Nokia sold phones in Finland.", "They swim.", "Octopuses crawl.")
        assertEquals("too much would go: left as it is", emptyList<String>(), TopicFocus.dropSideStories(short))
    }

    @Test fun picturesMatchWholeWords() {
        assertEquals(0, MediaFinder.relevance("car", "woman with a red scarf"))
        assertEquals(0, MediaFinder.relevance("cat", "education classroom"))
        assertEquals(1, MediaFinder.relevance("robots", "a robot arm"))
    }
}
