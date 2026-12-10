package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Project
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Settings
import com.videostudio.app.work.Pipeline
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * 3.47: a fresh install with NO keys at all writes scripts one after another with the app's own Pipeline, on the real
 * no-key services (only when LIVE_NOKEY_TOPICS is set; skipped in normal builds). Also records the Microsoft voice.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveNoKeyTest {
    @Test fun freshInstallWritesScriptsBackToBack() {
        val topics = System.getenv("LIVE_NOKEY_TOPICS").orEmpty().split("|").filter { it.isNotBlank() }
        assumeTrue(topics.isNotEmpty())
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settings = Settings(ctx)  // nothing set: exactly a fresh install
        val store = ProjectStore(File(ctx.filesDir, "projects"))
        val t0 = System.currentTimeMillis(); val out = StringBuilder()
        fun line(s: String) { val l = "[%6.1f s] %s".format((System.currentTimeMillis() - t0) / 1000.0, s); println("LIVE $l"); out.appendLine(l) }
        File("build/lite_prompt.txt").writeText(com.videostudio.app.ai.Prompts.scriptLite(Project(id = "x", topic = topics[0]), "", "Facts that surprise you", ""))
        if (System.getenv("LIVE_NOKEY_DUMP_ONLY") == "1") return
        var ok = 0
        for ((i, topic) in topics.withIndex()) {
            val s0 = System.currentTimeMillis()
            val p = Project(id = "nokey$i" + System.currentTimeMillis(), topic = topic, research = true); store.save(p)
            val pl = Pipeline(ctx, store, settings, log = { line("  $it") }, step = { s, _ -> line("  STEP $s") }, cancelled = { false })
            try { pl.writeScript(p) } catch (e: Throwable) { line("  FAILED: $e") }
            val good = p.scenes.size >= 3 && !p.writer.contains("built-in", true)
            if (good) ok++
            line("=== $topic: ${(System.currentTimeMillis() - s0) / 1000}s writer=${p.writer} scenes=${p.scenes.size} ${if (good) "OK" else "NO"}")
            p.scenes.forEach { line("     [${it.type}] ${it.say} | ${it.text}") }; line("     words=${p.scenes.sumOf { it.say.split(Regex("\\s+")).filter { w -> w.isNotBlank() }.size }}")
        }
        if (System.getenv("LIVE_NOKEY_VOICE") == "1") runCatching {
            val v = com.videostudio.app.voice.EdgeTts.speak("Octopuses have three hearts, and each one has a job.", "en-US-AndrewMultilingualNeural", "+0%", File(ctx.cacheDir, "v.mp3"))
            line("VOICE OK ${v.voice} ${"%.1f".format(v.seconds)} s, ${v.words.size} words")
        }.onFailure { line("VOICE FAILED $it") }
        line("SCRIPTS OK $ok / ${topics.size}")
        File("build/live_nokey_log.txt").writeText(out.toString())
    }
}
