package com.videostudio.app

import com.videostudio.app.ai.BackupAi
import com.videostudio.app.ai.BackupProvider
import com.videostudio.app.ai.JsonRepair
import com.videostudio.app.ai.Prompts
import com.videostudio.app.ai.extractJson
import com.videostudio.app.data.Project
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
import kotlin.concurrent.thread

/** 3.47: scripts with no keys at all — the compact prompt fits the no-key limits and messy replies are still read. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V347Test {
    private val script = """{"scenes":[{"say":"a"},{"say":"b"},{"say":"c"}]}"""

    @Test fun compactPromptFitsTheNoKeyLimitAndKeepsTheShape() {
        val p = Project(id = "x", topic = "Why honey never spoils").apply { researchNotes = "FACT — https://x.org\n".repeat(2000) }
        val big = JSONObject().put("scenes", org.json.JSONArray((1..18).map { JSONObject().put("say", "word ".repeat(12)).put("visual", JSONObject().put("type", "photo").put("query", "honey jar")) })).toString(1)
        val lite = Prompts.script(p, "", "facts", "", "Fix ALL of these: short", big, lite = true)
        assertTrue("under 15,000 chars (${lite.length})", lite.length <= Prompts.LITE_MAX_CHARS)
        for (k in listOf("\"scenes\"", "\"verdict\"", "\"hook_options\"", "\"publish\"", "\"sources\"", "\"emphasis\"", "question", "outro", "<current_script>"))
            assertTrue(k, lite.contains(k))
        val full = Prompts.script(p, "", "facts", "")
        assertTrue("the full playbook stays for Gemini and keyed services", full.length > lite.length)
    }

    @Test fun messyFreeAiRepliesAreRead() {
        val chatter = "Sure! Here is your script:\n```json\n$script\n```\nSupport us {pollinations.ai} 🌸"
        assertEquals(3, extractJson(chatter).getJSONArray("scenes").length())
        assertEquals(3, extractJson("""{"title":"t","scenes":[{"say":"a"},{"say":"b"},{"say":"c"},],}""").getJSONArray("scenes").length())
        val cut = """{"title":"t","scenes":[{"say":"a"},{"say":"b"},{"say":"c"},{"say":"d unfinish"""
        assertEquals("a cut-off reply keeps its finished scenes", 3, extractJson(cut).getJSONArray("scenes").length())
        assertNotNull(JsonRepair.find("""thinking {not json} then {"scenes":[1,2,3]} done"""))
    }

    /** Fake service that refuses anything longer than [max] chars with 413, like Pollinations' no-key tier. */
    private class Fake(val max: Int) {
        val server = ServerSocket(0); val port get() = server.localPort
        val sizes = java.util.Collections.synchronizedList(ArrayList<Int>())
        init {
            thread(isDaemon = true) {
                while (!server.isClosed) {
                    val sock = runCatching { server.accept() }.getOrNull() ?: break
                    thread(isDaemon = true) { runCatching { sock.use { s ->
                        val inp = s.getInputStream().bufferedReader(); val first = inp.readLine() ?: return@use
                        var len = 0
                        while (true) { val l = inp.readLine() ?: break; if (l.isEmpty()) break; if (l.lowercase().startsWith("content-length:")) len = l.substringAfter(":").trim().toInt() }
                        val buf = CharArray(len); var r = 0; while (r < len) { val n = inp.read(buf, r, len - r); if (n < 0) break; r += n }
                        val (c, body) = if (first.contains("/models")) 200 to """{"data":[]}""" else {
                            sizes.add(len); if (len > max) 413 to """{"error":"Prompt too long"}"""
                            else 200 to """{"choices":[{"message":{"content":${JSONObject.quote("""{"scenes":[{"say":"a"},{"say":"b"},{"say":"c"}]}""")}}}]}"""
                        }
                        s.getOutputStream().write("HTTP/1.1 $c X\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body".toByteArray())
                    } } }
                }
            }
        }
        fun stop() = server.close()
    }

    @Test fun noKeyServicesGetTheCompactPromptAndTooLargeFallsBack() {
        BackupAi.forget()
        val f = Fake(3000)
        try {
            val keyed = BackupProvider("keyed", "keyed", "http://127.0.0.1:${f.port}/v1", "k", listOf("m"), keyPage = "https://x")
            // A keyed service gets the full prompt first; on 413 it is asked again with the compact one.
            val r = BackupAi(listOf(keyed)).race("x".repeat(8000), { it.contains("scenes") }, lite = "short prompt")
            assertNotNull(r); assertTrue(f.sizes.first() > 3000 && f.sizes.last() < 3000)
            f.sizes.clear()
            val free = BackupProvider("free", "free", "http://127.0.0.1:${f.port}/v1", "", listOf("m"), keyPage = "https://x", needsKey = false)
            assertNotNull(BackupAi(listOf(free)).race("x".repeat(8000), { it.contains("scenes") }, lite = "short prompt"))
            assertEquals("a no-key service only ever sees the compact prompt", 1, f.sizes.size)
        } finally { f.stop() }
        val pipe = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipe.contains("scriptReply(prompt, litePrompt)") && pipe.contains("private fun scriptReplyBoth("))
    }
}
