package com.videostudio.app

import com.videostudio.app.ai.BackupAi
import com.videostudio.app.ai.BackupProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 3.26: free first (free Gemini keys, then free AIs raced three at a time), the paid key only as the last resort. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V326Test {
    private val script = """{"scenes":[{"say":"a"},{"say":"b"},{"say":"c"}]}"""

    /** A tiny fake OpenAI-compatible service on this machine: answers after [delayMs], or with [code]. */
    private class Fake(val delayMs: Long, val code: Int = 200, val reply: String) {
        val server = ServerSocket(0)
        val port get() = server.localPort
        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val sock = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) {
                        runCatching {
                            sock.use { s ->
                                val inp = s.getInputStream().bufferedReader()
                                val first = inp.readLine() ?: return@use
                                var len = 0
                                while (true) { val l = inp.readLine() ?: break; if (l.isEmpty()) break; if (l.lowercase().startsWith("content-length:")) len = l.substringAfter(":").trim().toInt() }
                                if (len > 0) { val buf = CharArray(len); var r = 0; while (r < len) { val n = inp.read(buf, r, len - r); if (n < 0) break; r += n } }
                                val body = when {
                                    first.contains("/models") -> """{"data":[]}"""
                                    code == 200 -> { Thread.sleep(delayMs); """{"choices":[{"message":{"content":${org.json.JSONObject.quote(reply)}}}]}""" }
                                    else -> """{"error":"daily limit reached"}"""
                                }
                                val c = if (first.contains("/models")) 200 else code
                                s.getOutputStream().write("HTTP/1.1 $c X\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body".toByteArray())
                            }
                        }
                    }
                }
            }
        }
        fun stop() = server.close()
    }
    private fun fake(delayMs: Long, code: Int = 200) = Fake(delayMs, code, script)

    @Test fun raceTakesTheFastestFreeAnswer() {
        BackupAi.forget()
        val slow = fake(4000); val busy = fake(0, 429); val quick = fake(300)
        try {
            fun p(id: String, s: Fake) = BackupProvider(id, id, "http://127.0.0.1:${s.port}/v1", "k", listOf("m"), keyPage = "https://x")
            val ai = BackupAi(listOf(p("slow", slow), p("busy", busy), p("quick", quick)), notice = { println("NOTICE $it") })
            val t0 = System.currentTimeMillis()
            val r = ai.race("write", { it.contains("scenes") })
            val ms = System.currentTimeMillis() - t0
            assertNotNull(r); assertEquals("quick · m", r!!.model)
            assertTrue("the race does not wait for the slow one ($ms ms)", ms < 2500)
        } finally { slow.stop(); busy.stop(); quick.stop() }
    }

    @Test fun raceGivesUpCleanlyWhenAllAreUsedUp() {
        BackupAi.forget()
        val a = fake(0, 429); val b = fake(0, 402)
        try {
            fun p(id: String, s: Fake) = BackupProvider(id, id, "http://127.0.0.1:${s.port}/v1", "k", listOf("m"), keyPage = "https://x")
            assertNull(BackupAi(listOf(p("a", a), p("b", b))).race("write", { true }))
        } finally { a.stop(); b.stop() }
    }

    @Test fun freeFirstOrderAndMoreFreeServices() {
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        val iFreeGemini = pipeline.indexOf("freeGemini(prompt, json = true, search = false)?.let { return it }")
        val iRace = pipeline.indexOf(".race(prompt, isScript)")
        val iPaid = pipeline.indexOf("using the paid Gemini key for this one (last resort)")
        assertTrue("free Gemini keys, then the free race, then the paid key", iFreeGemini in 1 until iRace && iRace < iPaid)
        assertTrue("research: free key first", pipeline.contains("freeGemini(Prompts.research(p), json = false, search = true)"))
        val ids = BackupAi.all(BackupAi.Keys()).map { it.id }
        for (id in listOf("cerebras", "sambanova", "huggingface", "github", "scaleway")) assertTrue(id, id in ids)
        assertTrue(ids.size >= 26)
        assertTrue("3.45: LLM7 keyless on its turbo model only", BackupAi.all(BackupAi.Keys(keyless = true)).first { it.id == "llm7" }.preferred == listOf("gpt-oss:20b"))
        assertTrue("free AIs try many models each", BackupAi.all(BackupAi.Keys()).first { it.id == "nvidia" }.maxModels >= 10)
    }
}
