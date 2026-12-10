package com.videostudio.app

import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.data.Scene
import com.videostudio.app.render.Scene3D
import com.videostudio.app.upload.BufferPacer
import com.videostudio.app.work.BufferQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.48: every named tool gets its logo, Buffer is paced per platform, no cartoon people in the 3D half. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V348Test {
    @Test fun newAndUnknownToolsGetALogo() {
        val scenes = listOf(
            Scene("NotebookLM turns your notes into a podcast.", type = "statement"),
            Scene("HeyGen and Synthesia make AI avatars, and Genspark AI does research.", type = "statement"),
            Scene("Then FooBarly writes the code.", type = "statement"),
        )
        BrandSpotter.mark(scenes, "Best AI tools")
        assertEquals("NotebookLM", scenes[0].brand)
        assertEquals("notebooklm.google.com", scenes[0].domain)
        assertEquals("HeyGen", scenes[1].brand)
        val second = scenes[1].brands.map { it.substringBefore('|') }
        assertTrue(second.toString(), "Synthesia" in second && "Genspark" in second)
        assertEquals("unknown tools get a name but no guessed domain", "FooBarly", scenes[2].brand)
        assertEquals("", scenes[2].domain)
        // "Generative AI" or "Google AI" are not new tools.
        assertTrue(BrandSpotter.unknownNames("Generative AI and Google AI help").isEmpty())
        // Not a tech video: no unknown names are added.
        val food = listOf(Scene("The McFlurry was born in Canada.", type = "statement"))
        BrandSpotter.mark(food, "Desserts"); assertTrue(food[0].brand.isBlank())
    }

    @Test fun officialDomainsAreTrusted() {
        assertTrue(BrandSpotter.trusted("ChatGPT", "chatgpt.com"))
        assertTrue(BrandSpotter.trusted("Gemini", "https://gemini.google.com/app"))
        assertFalse(BrandSpotter.trusted("ChatGPT", "chatgpt-free.net"))
        assertFalse(BrandSpotter.trusted("FooBarly", "foobarly.com"))
    }

    @Test fun bufferIsPacedPerPlatform() {
        var store = ""
        val pacer = BufferPacer({ store }, { store = it })
        val now = 1_800_000_000_000L
        assertTrue(pacer.allowedNow("tiktok", now))
        pacer.record("tiktok", now)
        assertFalse("TikTok waits hours between API posts", pacer.allowedNow("tiktok", now + 60_000))
        assertTrue(pacer.allowedNow("tiktok", now + BufferPacer.rule("tiktok").gapMs + 1))
        assertTrue("other platforms are not held up", pacer.allowedNow("instagram", now))
        assertEquals(24 * 3600_000L, BufferPacer.waitFor("You've published a large number of posts through the API. Please wait 24 hours"))
        assertTrue(BufferPacer.needsReconnect("There's an issue with your permissions. Refresh your connection"))
        pacer.block("facebook", 3600_000L, now)
        assertFalse(pacer.allowedNow("facebook", now + 1000))
        assertEquals("Instagram: posted · TikTok: waiting its turn",
            BufferQueue.mergeLines("Instagram: waiting its turn · TikTok: waiting its turn", listOf("Instagram: posted")))
    }

    @Test fun noCartoonPeopleAreChosen() {
        val lines = listOf("Employees work at the office every day", "Students read books to learn", "They celebrate the win",
            "People scroll their phone feed", "Detectives look for clues", "Nobody knows why it happened")
        for (l in lines) assertFalse(l, Scene3D.SHOTS[Scene3D.pick("statement", l, 3, -1)].startsWith("char-"))
        val plan = Scene3D.planShots(lines.map { Scene(it, type = "statement") }) { false }
        assertTrue(plan.none { it in Scene3D.CARTOON_PEOPLE })
    }
}
