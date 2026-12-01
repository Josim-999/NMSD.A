package com.videostudio.app

import com.videostudio.app.ai.BackupAi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 3.23: every OpenAI-compatible free provider from the awesome-free-llm-apis list is a backup script writer. */
class V323Test {
    @Test fun allFreeProvidersAreThere() {
        val all = BackupAi.all(BackupAi.Keys())
        val ids = all.map { it.id }
        for (id in listOf("zai", "nvidia", "groq", "alibaba", "mistral", "openrouter", "siliconflow", "cloudflare", "pollinations",
            "llm7", "modelscope", "opencode", "gonka", "ollama", "kilo", "cohere", "agnes", "xai", "chutes", "glhf", "ovh")) assertTrue(id, id in ids)
        assertEquals("no duplicates", ids.size, ids.toSet().size)
        assertTrue(all.all { it.base.startsWith("https://") && it.preferred.isNotEmpty() && it.keyPage.startsWith("https://") })
    }

    @Test fun keylessOnesWorkWithoutAKeyOnlyWhenAllowed() {
        val on = BackupAi.all(BackupAi.Keys(keyless = true)).associateBy { it.id }
        assertTrue(on.getValue("llm7").usable && on.getValue("ovh").usable && on.getValue("pollinations").usable)
        assertFalse("keyed services need their key", on.getValue("modelscope").usable)
        val off = BackupAi.all(BackupAi.Keys(keyless = false)).associateBy { it.id }
        assertFalse(off.getValue("llm7").usable); assertFalse(off.getValue("ovh").usable)
        assertTrue("a key makes it usable either way", BackupAi.all(BackupAi.Keys(keyless = false, llm7 = "x")).first { it.id == "llm7" }.usable)
    }

    @Test fun strongestWritersFirstAndGeminiStillLeads() {
        val all = BackupAi.all(BackupAi.Keys()).map { it.id }
        assertTrue("big-room services first", all.take(2) == listOf("zai", "nvidia"))
        assertTrue("new strong writers before the small ones", all.indexOf("llm7") < all.indexOf("siliconflow") && all.indexOf("opencode") < all.indexOf("cloudflare"))
        assertEquals("nvidia's best free writer first", "moonshotai/kimi-k2.6", BackupAi.all(BackupAi.Keys()).first { it.id == "nvidia" }.preferred.first())
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("speed lock: the paid Gemini key still writes first", pipeline.contains("return g.generate(prompt, settings.researchModel, json = true"))
    }
}
