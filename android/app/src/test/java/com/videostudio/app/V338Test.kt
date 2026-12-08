package com.videostudio.app

import com.videostudio.app.data.KeysFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 3.38: one file lists every free AI provider the app supports and imports back into it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V338Test {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun prefs() = ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    @Test fun everyProviderInTheAppHasAFieldWithAFreeKeyPage() {
        val provIds = com.videostudio.app.ai.BackupAi.all(com.videostudio.app.data.Settings(ctx).aiKeys()).map { it.id }
        val id2pref = mapOf("zai" to "zai_key","nvidia" to "nvidia_key","groq" to "groq_key","llm7" to "llm7_key",
            "cerebras" to "cerebras_key","sambanova" to "sambanova_key","huggingface" to "huggingface_key",
            "github" to "github_models_key","scaleway" to "scaleway_key","modelscope" to "modelscope_key",
            "opencode" to "opencode_key","gonka" to "gonka_key","ollama" to "ollama_key","kilo" to "kilo_key",
            "cohere" to "cohere_key","agnes" to "agnes_key","xai" to "xai_key","chutes" to "chutes_key",
            "glhf" to "glhf_key","ovh" to "ovh_key","alibaba" to "alibaba_key","mistral" to "mistral_key",
            "openrouter" to "openrouter_key","siliconflow" to "siliconflow_key","cloudflare" to "cloudflare_token",
            "pollinations" to "pollinations_key")
        val have = KeysFile.FIELDS.map { it.pref }.toSet()
        for (id in provIds) {
            // 3.42: AI Horde is keyless (public anonymous token), so there is nothing for the owner to store in the keys file.
            if (id == "aihorde") continue
            val pref = id2pref[id] ?: error("no file field mapped for provider $id")
            assertTrue("keys file is missing $id ($pref)", pref in have)
        }
        assertTrue("free Gemini keys first", KeysFile.FIELDS.first().pref == "gemini_free_keys")
        assertTrue(have.contains("pexels_key") && have.contains("pixabay_key"))
        for (f in KeysFile.FIELDS) assertTrue("${f.pref} needs a signup link", f.page.startsWith("https://"))
    }

    @Test fun templateRoundTripsThroughImport() {
        prefs().edit().clear().commit()
        assertTrue(KeysFile.template(ctx).contains("gemini_free_keys = "))
        val filled = """
            # my keys
            gemini_free_keys = AIzaFREE1aaaaaaaaaaaaaaaaaaaaaaa, AIzaFREE2bbbbbbbbbbbbbbbbbbbbbbb
            groq_key = gsk_test123   # from the console
            cloudflare_account = acc999
            cloudflare_token = cftok888
            not_a_key = hacker
            buffer_key = should_not_be_here
        """.trimIndent()
        assertEquals(4, KeysFile.import(ctx, filled))
        assertEquals("gsk_test123", prefs().getString("groq_key", ""))
        assertEquals("AIzaFREE1aaaaaaaaaaaaaaaaaaaaaaa, AIzaFREE2bbbbbbbbbbbbbbbbbbbbbbb", prefs().getString("gemini_free_keys", ""))
        assertEquals("acc999", prefs().getString("cloudflare_account", ""))
        assertFalse("unknown names are ignored", prefs().contains("not_a_key"))
        assertFalse("non-AI buffer key is not importable here", prefs().contains("buffer_key"))
    }

    @Test fun wiredIntoTheUi() {
        fun src(p: String) = File("src/main/java/com/videostudio/app/$p").readText()
        assertTrue(src("ui/RestoreKeys.kt").contains("Import keys from a file") && src("ui/RestoreKeys.kt").contains("Make / refresh the keys file"))
        assertTrue(src("data/KeysFileWriter.kt").contains("VideoStudio-keys.txt"))
    }
}
