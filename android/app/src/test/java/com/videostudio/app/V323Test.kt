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
        assertTrue(on.getValue("ovh").usable && on.getValue("pollinations").usable)
        // 3.41: OpenRouter ":free" and Kilo's gateway also answer anonymously, so keyless users now get 4 free writers, no key.
        assertTrue("openrouter + kilo keyless too", on.getValue("openrouter").usable && on.getValue("kilo").usable)
        assertEquals("kilo uses its anonymous gateway when keyless (3.44 route)", "https://api.kilo.ai/api/gateway", on.getValue("kilo").base)
        assertTrue("3.45: LLM7 keyless again, its turbo model only (re-checked 7 Dec 2026)", on.getValue("llm7").usable && on.getValue("llm7").preferred == listOf("gpt-oss:20b"))
        assertFalse("keyed services need their key", on.getValue("modelscope").usable)
        val off = BackupAi.all(BackupAi.Keys(keyless = false)).associateBy { it.id }
        assertFalse(off.getValue("ovh").usable)
        assertFalse("keyless off: openrouter + kilo need a key again", off.getValue("openrouter").usable || off.getValue("kilo").usable)
        assertTrue("a key makes it usable either way", BackupAi.all(BackupAi.Keys(keyless = false, llm7 = "x")).first { it.id == "llm7" }.usable)
    }

    @Test fun strongestWritersFirstAndGeminiStillLeads() {
        val all = BackupAi.all(BackupAi.Keys()).map { it.id }
        assertTrue("big-room services first", all.take(2) == listOf("zai", "nvidia"))
        assertTrue("new strong writers before the small ones", all.indexOf("llm7") < all.indexOf("siliconflow") && all.indexOf("opencode") < all.indexOf("cloudflare"))
        assertEquals("nvidia's best free writer first", "moonshotai/kimi-k2.6", BackupAi.all(BackupAi.Keys()).first { it.id == "nvidia" }.preferred.first())
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("3.26: free first, the paid key is the last resort (and still writes first when Free AIs first is off)", pipeline.contains("return g.generate(prompt, settings.researchModel, json = true") && pipeline.contains("(last resort)"))
    }
}
