package com.videostudio.app

import com.videostudio.app.ai.MyServer
import com.videostudio.app.ai.WebResearch
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.52: the owner's own AI server writes first, and live web research works with no key. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V352Test {
    @Test fun serverAddressesBecomeApiBases() {
        assertEquals("https://ai.example.com/api", MyServer.base("ai.example.com"))
        assertEquals("http://100.64.0.5:11434/v1", MyServer.base("http://100.64.0.5:11434/"))
        assertEquals("https://x.hf.space/v1", MyServer.base("https://x.hf.space/v1/chat/completions"))
        assertEquals("http://box:4000/v1", MyServer.base("http://box:4000/v1"))
        assertEquals("", MyServer.base("  "))
        assertNull(MyServer.provider("", "k", "m"))
        val p = MyServer.provider("http://pc:11434", "", "qwen3:8b")!!
        assertTrue(p.usable && p.preferred == listOf("qwen3:8b") && p.id == "myserver")
    }

    @Test fun searchWordsAndNewsFeed() {
        assertEquals("octopuses have three hearts", WebResearch.query("Why octopuses have three hearts?"))
        val rss = """<rss><channel><item><title>OpenAI ships GPT-6 Luna - Reuters</title><link>https://news.google.com/a1</link>
            <pubDate>Sat, 20 Dec 2026 10:00:00 GMT</pubDate><source url="https://reuters.com">Reuters</source></item></channel></rss>"""
        val two = WebResearch.parseNewsRss(rss.replace("</channel>", "<item><title>Older story - AP</title><link>https://news.google.com/a0</link><pubDate>Mon, 01 Jun 2026 10:00:00 GMT</pubDate><source url=\"https://apnews.com\">AP</source></item></channel>"))
        assertEquals(listOf("https://reuters.com", "https://apnews.com"), two.map { it.url })  // newest first
        val n = WebResearch.parseNewsRss(rss).single()
        assertEquals("OpenAI ships GPT-6 Luna (Reuters, 20 Dec 2026)", n.text)
        assertEquals("https://reuters.com", n.url)
    }

    @Test fun pageSentencesKeepFactsAndDropMenus() {
        val page = "Accept cookie settings to continue reading this page today. Octopuses have three hearts and blue blood in their bodies. " +
            "The systemic heart stops beating when an octopus swims, about 70 percent of the time. Click here."
        val s = WebResearch.factSentences(page, "octopuses have three hearts")
        assertEquals(2, s.size)
        assertTrue(s.none { it.contains("cookie") })
    }

    @Test fun researchRunsEverySourceWithNoKey() {
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.path ?: ""
                return when {
                    path.startsWith("/news") -> MockResponse().setBody("<rss><item><title>Octopus study surprises scientists - BBC</title><link>https://bbc.example/o</link><pubDate>Sat, 20 Dec 2026 09:00:00 GMT</pubDate><source>BBC</source></item></rss>")
                    path.startsWith("/wsearch") -> MockResponse().setBody("""{"pages":[{"key":"Octopus"}]}""")
                    path.startsWith("/wsum/") -> MockResponse().setBody("""{"type":"standard","extract":"Octopuses have three hearts that pump blue blood around the body.","content_urls":{"desktop":{"page":"https://en.wikipedia.org/wiki/Octopus"}}}""")
                    path.startsWith("/hn") -> MockResponse().setBody("""{"hits":[{"title":"Why octopus hearts stop","url":"https://blog.example/hearts","points":120,"created_at":"2026-12-19T00:00:00Z","objectID":"1"}]}""")
                    path.startsWith("/searx/search") -> MockResponse().setBody("""{"results":[{"url":"https://sci.example/a","content":"Two of the three hearts pump blood to the gills of the octopus."}]}""")
                    path.startsWith("/read/") -> MockResponse().setBody("Octopuses have three hearts, and the main one stops while they swim 2 metres.")
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }
        server.start()
        try {
            val u = server.url("/").toString().trimEnd('/')
            val notes = WebResearch(searxUrl = "$u/searx", news = "$u/news", wikiSearch = "$u/wsearch", wikiSummary = "$u/wsum/",
                hn = "$u/hn", reader = "$u/read/").notes("why octopuses have three hearts")
            assertTrue(notes, notes.startsWith("Live web research"))
            assertTrue(notes.contains("(BBC, 20 Dec 2026) — https://bbc.example/o"))
            assertTrue(notes, notes.contains("wikipedia.org/wiki/Octopus"))
            assertTrue(notes.contains("Why octopus hearts stop (Hacker News, 2026-12-19)"))
            assertTrue(notes, notes.contains("gills") && notes.contains("2 metres"))
        } finally { server.shutdown() }
    }
}
