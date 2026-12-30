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

/** 3.58, real services, only when asked: LIVE_BN_TOPICS='a|b' writes Bangla scripts, LIVE_BN_VOICE=1 records the voice. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveBanglaTest {
    @Test fun scripts() {
        val topics = System.getenv("LIVE_BN_TOPICS").orEmpty().split("|").filter { it.isNotBlank() }
        assumeTrue(topics.isNotEmpty())
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val settings = Settings(ctx); val store = ProjectStore(File(ctx.filesDir, "projects"))
        val log = File("build/live_bangla_log.txt"); log.writeText("")
        val t0 = System.currentTimeMillis()
        fun line(s: String) = log.appendText("[%6.1f] %s\n".format((System.currentTimeMillis() - t0) / 1000.0, s))
        for ((i, topic) in topics.withIndex()) {
            val p = Project(id = "bn$i", topic = topic, research = true, language = "Bangla"); store.save(p)
            try { Pipeline(ctx, store, settings, log = { line("  $it") }, step = { s, _ -> line("  STEP $s") }, cancelled = { false }).writeScript(p) } catch (e: Throwable) { line("FAILED $e") }
            line("=== $topic writer=${p.writer} words=${p.scenes.sumOf { it.say.split(" ").size }}")
            File("build/live_bangla_$i.json").writeText(p.toJson().toString(1))
            p.scenes.forEach { line("[${it.type}] ${it.say} | ${it.text} | ${it.items} | q=${it.query}") }
            line("GATE ${com.videostudio.app.ai.ContentGate.check(p, p.writer, "built-in")}")
        }
    }

    /** LIVE_BN_JSON=<file>: an answer a free AI gave to build/bangla_prompt.txt, taken through the app's own steps. */
    @Test fun answer() {
        assumeTrue(System.getenv("LIVE_BN_JSON") != null)
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val p = Project(id = "bnj", topic = "why phone batteries die in the cold", research = true, language = "Bangla")
        File("build/bangla_prompt.txt").writeText(com.videostudio.app.ai.Prompts.scriptLite(p, "", "Facts that surprise you", ""))
        val f = File(System.getenv("LIVE_BN_JSON")!!); if (!f.exists()) return
        val pl = Pipeline(ctx, ProjectStore(File(ctx.filesDir, "projects")), Settings(ctx), log = {}, step = { _, _ -> }, cancelled = { false })
        pl.javaClass.getDeclaredMethod("applyScript", Project::class.java, org.json.JSONObject::class.java).apply { isAccessible = true }.invoke(pl, p, com.videostudio.app.ai.extractJson(f.readText()))
        val r = com.videostudio.app.ai.ScriptCheck.check(p.scenes, 60, sources = p.sources.map { it.claim + " " + it.url }, language = "Bangla")
        File("build/bangla_answer.txt").writeText("score ${r.score}\n${r.issues.joinToString("\n")}\nGATE ${com.videostudio.app.ai.ContentGate.check(p)}\n${p.ytTitle}\n${p.description}\n${p.teaser}\nwords ${p.scenes.sumOf { it.say.split(" ").size }}\n" +
            p.scenes.joinToString("\n") { "[${it.type}] ${it.say} | ${it.text} | ${it.value} ${it.label} ${it.items} | em=${it.emphasis} q=${it.query}" })
    }

    @Test fun voice() {
        assumeTrue(System.getenv("LIVE_BN_VOICE") == "1")
        val text = "শীতে আপনার ফোন কেন হঠাৎ বন্ধ হয়ে যায়? দোষটা কিন্তু ফোনের না। ব্যাটারির ভেতরে লিথিয়াম আয়ন তখন খুব ধীরে চলে। কিন্তু আসল চমকটা এখানেই। পকেটে রেখে একটু গরম করলেই ফোন আবার জেগে ওঠে।"
        val f = File("build/live_bangla.mp3")
        val r = com.videostudio.app.voice.BanglaVoice.speak(text, "bn-BD-PradeepNeural", "+0%", f)
        File("build/live_bangla_voice.txt").writeText("${r.seconds} s, ${r.words.size} words, takes=${com.videostudio.app.voice.BanglaVoice.plan(text).size}, bytes=${f.length()}\n" + r.words.joinToString("\n") { "%.2f-%.2f %s".format(it.start, it.end, it.text) })
    }
}
