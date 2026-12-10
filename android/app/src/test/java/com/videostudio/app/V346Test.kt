package com.videostudio.app

import com.videostudio.app.ai.BackupAi
import com.videostudio.app.ai.BackupProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** 3.46: the no-key free AIs keep working after a reinstall (no keys at all). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V346Test {
    private val script = """{"scenes":[{"say":"a"},{"say":"b"},{"say":"c"}]}"""

    /** Fake service: each chat call gets the next (code, body) from [replies] (the last one repeats). */
    private class Fake(val replies: List<Pair<Int, String>>) {
        val server = ServerSocket(0)
        val port get() = server.localPort
        val calls = AtomicInteger()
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
                                val (c, body) = if (first.contains("/models")) 200 to """{"data":[]}"""
                                    else replies[minOf(calls.getAndIncrement(), replies.lastIndex)]
                                s.getOutputStream().write("HTTP/1.1 $c X\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body".toByteArray())
                            }
                        }
                    }
                }
            }
        }
        fun stop() = server.close()
    }

    private fun p(id: String, f: Fake) = BackupProvider(id, id, "http://127.0.0.1:${f.port}/v1", "", listOf("m"), keyPage = "https://x", needsKey = false)

    @Test fun thinkingOnlyAnswerIsKept() {
        BackupAi.forget()
        val reasoning = JSONObject().put("role", "assistant").put("content", "").put("reasoning", "Let me write it. Draft: $script")
        val f = Fake(listOf(200 to JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("message", reasoning))).toString()))
        try {
            val r = BackupAi(listOf(p("think", f))).race("write", { it.contains("scenes") })
            assertNotNull("a reply only in 'reasoning' is used, not thrown away", r)
            assertEquals(script, r!!.text)
        } finally { f.stop() }
        assertEquals("plain", BackupAi.answerText(JSONObject().put("content", "plain")))
        assertEquals("x", BackupAi.answerText(JSONObject().put("content", JSONObject.NULL).put("reasoning_content", "x")))
    }

    @Test fun shortRetryAfterIsWaitedOutNotTwelveHours() {
        BackupAi.forget()
        // Pollinations' no-key gap: 402 + "Retry after 2s" → wait, then the same service writes it.
        val limit = """{"status":402,"error":{"code":"FREE_LIMIT","message":"Free limit reached: 1 reply every 45 seconds per IP. Retry after 2s"}}"""
        val ok = """{"choices":[{"message":{"content":${JSONObject.quote(script)}}}]}"""
        val f = Fake(listOf(402 to limit, 200 to ok))
        try {
            val r = BackupAi(listOf(p("pollinations", f)), deadline = System.currentTimeMillis() + 40_000).race("write", { it.contains("scenes") })
            assertNotNull("waited 2 s and wrote it", r)
            assertEquals(2, f.calls.get())
        } finally { f.stop() }
        assertTrue("45 s gap is short, not a day", BackupAi.busyFrom(402, limit.replace("Retry after 2s", ""), null).message!!.contains("45s"))
        assertTrue(BackupAi.busyFrom(429, """{"retry_after":3600}""", null).message!!.contains("60 min"))
        assertTrue(BackupAi.busyFrom(429, "Rate limit: 50 requests per day", null).message!!.contains("daily"))
        assertTrue("402 alone is not 'daily' any more", !BackupAi.busyFrom(402, "{}", null).message!!.contains("daily"))
        assertTrue(BackupAi.busyFrom(429, "", "7").message!!.contains("7s"))
    }

    @Test fun noKeyWritersInTheOrderThatWorksLive() {
        val none = BackupAi.all(BackupAi.Keys(keyless = true)).filter { it.usable }
        val order = BackupAi.noKeyOrder(none).map { it.id }
        assertEquals("pollinations", order.first())
        assertTrue(order.indexOf("kilo") < order.indexOf("ovh") && order.indexOf("ovh") < order.indexOf("llm7") && order.indexOf("llm7") < order.indexOf("aihorde"))
        val withGroq = BackupAi.noKeyOrder(BackupAi.all(BackupAi.Keys(groq = "g", keyless = true)).filter { it.usable }).map { it.id }
        assertTrue("owner's keyed free AI right after Pollinations", withGroq.indexOf("groq") == 1)
        val poll = none.first { it.id == "pollinations" }
        assertEquals(listOf("openai-fast", "openai"), poll.preferred)
        assertTrue(none.first { it.id == "kilo" }.preferred.take(2).contains("kilo-auto/free"))
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue("sliding window, still three at a time", ai.contains("val queue = ArrayDeque(ready)") && ai.contains("width: Int = 3"))
        val pipe = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("job retries in minutes when only no-key AIs are busy", pipe.contains("BackupAi.soonestReadyInMs(usable) < 5 * 60_000"))
        assertTrue("no stale 'home screen' restore hint", !pipe.contains("Restore my keys\\\" on the home screen"))
    }
}
