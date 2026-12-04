package com.videostudio.app

import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.ai.VisionCheck
import com.videostudio.app.data.Scene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 3.13: logos are checked by Gemini; everyday-word brands only when the topic is about them. */
class V313Test {
    @Test fun everydayWordBrandsNeedTheTopic() {
        val scenes = listOf(
            Scene("Investors watched Apple closely after the launch.", type = "statement", text = "All eyes on the launch"),
            Scene("Meanwhile Netflix raised its prices again.", type = "statement", text = "Prices go up"),
        )
        assertEquals("Netflix is unambiguous; Apple needs the topic", 1, BrandSpotter.mark(scenes, "Streaming prices in 2026"))
        assertEquals("", scenes[0].brand)
        assertEquals("Netflix", scenes[1].brand)
        val again = listOf(Scene("Investors watched Apple closely after the launch.", type = "statement", text = "All eyes on the launch"))
        assertEquals(1, BrandSpotter.mark(again, "Why Apple's new iPhone matters"))
        assertEquals("apple.com", again[0].domain)
    }

    @Test fun logoCheckAsksForTheOfficialCurrentLogo() {
        val p = VisionCheck.logoPrompt("Google Gemini", "gemini.google.com")
        assertTrue(p.contains("official logo") && p.contains("gemini.google.com") && p.contains("another company"))
        assertTrue(VisionCheck.answer("YES"))
        assertTrue(!VisionCheck.answer("NO"))
    }
}
