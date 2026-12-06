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
 * Real end-to-end script run on a real Gemini key, with the app's own Pipeline (only when LIVE_GEMINI_KEY is set;
 * skipped in normal builds). Prints a timestamp on every log line so each slow step shows.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveScriptSpeedTest {
    companion object { const val SPEED_LIMIT_S = 90 }
    @Test fun manyTopics() {
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty()
        val topics = System.getenv("LIVE_TOPICS").orEmpty().split("|").filter { it.isNotBlank() }
        assumeTrue(key.isNotBlank() && topics.isNotEmpty())
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settings = Settings(ctx).apply { geminiKey = key; geminiPremium = true; geminiFreeKeysText = System.getenv("LIVE_FREE_KEYS").orEmpty() }
        val store = ProjectStore(File(ctx.filesDir, "projects"))
        val out = java.util.concurrent.ConcurrentHashMap<Int, String>()
        topics.mapIndexed { i, topic -> Thread {
            val t0 = System.currentTimeMillis(); val sb = StringBuilder("=== $topic\n")
            fun line(s: String) { sb.appendLine("[%5.1f s] %s".format((System.currentTimeMillis() - t0) / 1000.0, s)) }
            val p = Project(id = "live$i" + System.currentTimeMillis(), topic = topic, research = true); store.save(p)
            val pl = Pipeline(ctx, store, settings, log = { line(it) }, step = { s, _ -> line("STEP $s") }, cancelled = { false })
            try { pl.writeScript(p) } catch (e: Throwable) { line("FAILED: $e") }
            // The render step re-checks the gate; time what it would fix before making the video.
            val gate = com.videostudio.app.ai.ContentGate.check(p, p.writer, "built-in writer")
            line("TOTAL ${(System.currentTimeMillis() - t0) / 1000} s, scenes=${p.scenes.size}, gate-at-render=${gate.size} ${gate.take(2)}")
            line("JUDGE poll=${com.videostudio.app.ai.JudgeMode.hasPoll(p)} verdict=${com.videostudio.app.ai.JudgeMode.hasVerdict(p)} words=${p.scenes.sumOf { it.say.split(" ").size }}")
            // 3.32: LIVE_DUMP_DIR saves the finished project as a cloud job (no keys inside) for the cloud proof run.
            System.getenv("LIVE_DUMP_DIR")?.let { d -> File(d, "job$i.json").writeText(org.json.JSONObject().put("project", p.toJson()).toString()) }
            p.scenes.forEach { sb.appendLine("   [${it.type}] ${it.say} | ${it.text} ${if (it.items.isEmpty()) "" else it.items}") }
            out[i] = sb.toString()
        }.apply { start() } }.forEach { it.join() }
        File("build/live_many_log.txt").writeText(out.toSortedMap().values.joinToString("\n"))
        // The owner's locked speed rule: every script within SPEED_LIMIT_S on the paid key.
        val slow = out.values.mapNotNull { Regex("TOTAL (\\d+) s").find(it)?.groupValues?.get(1)?.toInt() }.filter { it > SPEED_LIMIT_S }
        org.junit.Assert.assertTrue("Scripts slower than $SPEED_LIMIT_S s: $slow", slow.isEmpty())
        // Speed never at the cost of the rules: every script keeps the judge poll and the verdict and passes the gate.
        org.junit.Assert.assertTrue("Judge structure or gate missing:\n" + out.values.joinToString("\n"), out.values.all { it.contains("poll=true verdict=true") && it.contains("gate-at-render=0") })
    }

    @Test fun wholeScriptStep() {
        assumeTrue(System.getenv("LIVE_TOPICS").isNullOrBlank())
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty()
        assumeTrue(key.isNotBlank())
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settings = Settings(ctx).apply { geminiKey = key; geminiPremium = true }
        val store = ProjectStore(File(ctx.filesDir, "projects"))
        val t0 = System.currentTimeMillis()
        val out = StringBuilder()
        fun line(s: String) { val l = "[%5.1f s] %s".format((System.currentTimeMillis() - t0) / 1000.0, s); println("LIVE $l"); out.appendLine(l) }
        val p = Project(id = "live" + System.currentTimeMillis(), topic = System.getenv("LIVE_TOPIC") ?: "Why Netflix's password sharing crackdown worked", research = true)
        store.save(p)
        val pipeline = Pipeline(ctx, store, settings, log = { line(it) }, step = { s, _ -> line("STEP $s") }, cancelled = { false })
        try { pipeline.writeScript(p) } catch (e: Throwable) { line("FAILED: $e") }
        line("TOTAL ${(System.currentTimeMillis() - t0) / 1000} s, writer=${p.writer}, scenes=${p.scenes.size}")
        File("build/live_script_log.txt").writeText(out.toString() + "\n" + p.scenes.joinToString("\n") { "[${it.type}] ${it.say} | ${it.text} ${it.items}" })
    }
}
