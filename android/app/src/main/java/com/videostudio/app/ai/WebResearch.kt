package com.videostudio.app.ai

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 3.52: live internet research with no key, no account and no server — the Perplexica / OpenDeepSearch pattern
 * (search → read the top pages → keep the facts with their sources) done on the phone over plain HTTPS.
 *
 * Sources, all public and keyless, asked at the same time:
 *  - Google News RSS: today's headlines on the topic, with date and outlet (fresh news).
 *  - Wikipedia search + summaries: the background facts.
 *  - Hacker News (Algolia API): the newest tech/AI stories and the pages they link to.
 *  - The owner's own SearXNG server, only when its address is set in Settings (Perplexica's search engine).
 * The best few linked pages are read through Jina Reader (r.jina.ai, keyless) and their fact sentences kept.
 * No AI round is added: the notes go to the script writer like Gemini's research does. Capped at [BUDGET_MS].
 */
class WebResearch(
    private val searxUrl: String = "",
    private val news: String = "https://news.google.com/rss/search",
    private val wikiSearch: String = "https://en.wikipedia.org/w/rest.php/v1/search/page",
    private val wikiSummary: String = "https://en.wikipedia.org/api/rest_v1/page/summary/",
    private val hn: String = "https://hn.algolia.com/api/v1/search",
    private val reader: String = "https://r.jina.ai/",
    private val wikiSearchBn: String = "https://bn.wikipedia.org/w/rest.php/v1/search/page",
    private val wikiSummaryBn: String = "https://bn.wikipedia.org/api/rest_v1/page/summary/",
    private val wikiApiBn: String = "https://bn.wikipedia.org/w/api.php",
) {
    data class Note(val text: String, val url: String, val source: String)

    private val http = OkHttpClient.Builder().connectTimeout(6, TimeUnit.SECONDS).readTimeout(9, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS).build()

    private fun get(url: String, accept: String = "*/*"): String? = runCatching {
        http.newCall(Request.Builder().url(url).header("User-Agent", "VideoStudioApp/3.52 (Android)").header("Accept", accept).build())
            .execute().use { if (it.isSuccessful) it.body?.string() else null }
    }.getOrNull()

    /** Everything found, newest news first, then pages read, then background; at most [MAX_NOTES]. */
    fun research(topic: String): List<Note> {
        val q = query(topic)
        if (q.isBlank()) return emptyList()
        if (Bangla.has(q)) return bangla(topic, q)
        val pool = Executors.newFixedThreadPool(4)
        try {
            val jobs = listOf(
                pool.submit(Callable { runCatching { googleNews(q) }.getOrDefault(emptyList()) }),
                pool.submit(Callable { runCatching { wikipedia(q, topic) }.getOrDefault(emptyList()) }),
                pool.submit(Callable { runCatching { hackerNews(q) }.getOrDefault(emptyList()) }),
                pool.submit(Callable { runCatching { searx(q) }.getOrDefault(emptyList()) }),
            )
            val end = System.currentTimeMillis() + SEARCH_MS
            val found = jobs.map { f -> runCatching { f.get((end - System.currentTimeMillis()).coerceAtLeast(1), TimeUnit.MILLISECONDS) }.getOrDefault(emptyList()) }
            val (newsAll, wiki, hnAll, searxAll) = found
            // 3.57: only what is about this topic goes on; other stories the search returned made videos with 2-3 topics.
            val newsNotes = TopicFocus.best(newsAll, topic) { it.text }
            val hnLinks = TopicFocus.best(hnAll, topic) { it.text }
            val searxLinks = searxAll.filter { TopicFocus.about(it.text, topic) }
            // Read the best linked pages (SearXNG results first, then Hacker News links) at the same time.
            val links = (searxLinks + hnLinks).map { it.url }.filter { it.startsWith("http") && !it.contains("wikipedia.org") }.distinct().take(READ_PAGES)
            val readEnd = System.currentTimeMillis() + READ_MS
            val pages = links.map { u -> pool.submit(Callable { runCatching { readPage(u, q).filter { TopicFocus.coverage(it.text, TopicFocus.subject(topic)) > 0 } }.getOrDefault(emptyList()) }) }
                .flatMap { f -> runCatching { f.get((readEnd - System.currentTimeMillis()).coerceAtLeast(1), TimeUnit.MILLISECONDS) }.getOrDefault(emptyList()) }
            return (newsNotes.take(6) + searxLinks.filter { it.text.isNotBlank() }.take(4) + pages.take(8) + hnLinks.filter { it.text.isNotBlank() }.take(3) + wiki.take(8))
                .distinctBy { it.text.lowercase(Locale.ROOT).take(80) }.take(MAX_NOTES)
        } finally { pool.shutdownNow() }
    }

    /** The research notes in the same "FACT — source URL" form Gemini's research uses. */
    fun notes(topic: String): String {
        val found = research(topic)
        if (found.isEmpty()) return ""
        return "Live web research (${java.text.SimpleDateFormat("d MMM yyyy", Locale.US).format(java.util.Date())}; newest first):\n" +
            found.joinToString("\n") { "${it.text} — ${it.url}" }
    }

    /**
     * 3.58: a topic typed in Bangla: Bangladesh's news and the Bangla Wikipedia, plus the same article in English (it is
     * usually much longer). Same time limit as the English research, no AI round.
     */
    private fun bangla(topic: String, q: String): List<Note> {
        val stems = Bangla.topicWords(topic)
        fun about(t: String) = stems.isEmpty() || Bangla.nfc(t).let { n -> stems.any { n.contains(it) } }
        val pool = Executors.newFixedThreadPool(2)
        try {
            val newsJob = pool.submit(Callable { runCatching { googleNews(q, bn = true).filter { about(it.text) } }.getOrDefault(emptyList()) })
            val wikiJob = pool.submit(Callable { runCatching { banglaWiki(q, stems) }.getOrDefault(emptyList()) })
            val end = System.currentTimeMillis() + BUDGET_MS
            fun left() = (end - System.currentTimeMillis()).coerceAtLeast(1)
            val wiki = runCatching { wikiJob.get(left(), TimeUnit.MILLISECONDS) }.getOrDefault(emptyList())
            val fresh = runCatching { newsJob.get(left(), TimeUnit.MILLISECONDS) }.getOrDefault(emptyList())
            return (fresh.take(6) + wiki).distinctBy { it.text.take(80) }.take(MAX_NOTES)
        } finally { pool.shutdownNow() }
    }

    private fun banglaWiki(q: String, stems: List<String>): List<Note> {
        fun search(words: String) = get(wikiSearchBn.toHttpUrl().newBuilder().addQueryParameter("q", words).addQueryParameter("limit", "1").build().toString())
            ?.let { JSONObject(it).optJSONArray("pages")?.optJSONObject(0)?.optString("key") }?.takeIf { it.isNotBlank() }
        val key = search(q) ?: stems.takeIf { it.isNotEmpty() }?.let { search(it.joinToString(" ")) } ?: return emptyList()
        if (stems.isNotEmpty() && stems.none { Bangla.nfc(key).contains(it) }) return emptyList()
        fun summary(base: String, k: String): List<Note> {
            val o = JSONObject(get(base + java.net.URLEncoder.encode(k, "UTF-8").replace("+", "_")) ?: return emptyList())
            if (o.optString("type") == "disambiguation") return emptyList()
            return sentences(o.optString("extract")).map { Note(it, o.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page").orEmpty(), "Wikipedia") }
        }
        val own = runCatching { summary(wikiSummaryBn, key) }.getOrDefault(emptyList())
        val pages = runCatching {
            JSONObject(get(wikiApiBn.toHttpUrl().newBuilder().addQueryParameter("action", "query").addQueryParameter("prop", "langlinks")
                .addQueryParameter("lllang", "en").addQueryParameter("format", "json").addQueryParameter("redirects", "1").addQueryParameter("titles", key.replace('_', ' ')).build().toString())!!)
                .getJSONObject("query").getJSONObject("pages")
        }.getOrNull()
        val english = pages?.keys()?.asSequence()?.mapNotNull { pages.optJSONObject(it)?.optJSONArray("langlinks")?.optJSONObject(0)?.optString("*") }?.firstOrNull { it.isNotBlank() }
        return own.take(5) + (english?.let { runCatching { summary(wikiSummary, it.replace(' ', '_')) }.getOrDefault(emptyList()) } ?: emptyList()).take(10)
    }

    private fun googleNews(q: String, bn: Boolean = false): List<Note> {
        val url = news.toHttpUrl().newBuilder().addQueryParameter("q", q).addQueryParameter("hl", if (bn) "bn" else "en-US")
            .addQueryParameter("gl", if (bn) "BD" else "US").addQueryParameter("ceid", if (bn) "BD:bn" else "US:en").build().toString()
        return parseNewsRss(get(url, "application/rss+xml") ?: return emptyList())
    }

    private fun wikipedia(q: String, topic: String): List<Note> {
        fun find(words: String) = get(wikiSearch.toHttpUrl().newBuilder().addQueryParameter("q", words).addQueryParameter("limit", "2").build().toString())
            ?.let { JSONObject(it).optJSONArray("pages") }?.takeIf { it.length() > 0 }
        // 3.57: a long title ("CV vs Resume: The Shocking Difference") finds no article; its subject words do.
        val core = TopicFocus.subjectWords(topic).joinToString(" ")
        val pages = find(q) ?: core.takeIf { it.isNotBlank() && !it.equals(q, true) }?.let { find(it) } ?: return emptyList()
        val out = ArrayList<Note>()
        for (i in 0 until minOf(2, pages.length())) {
            val key = pages.optJSONObject(i)?.optString("key").orEmpty()
            if (key.isBlank()) continue
            val o = runCatching { JSONObject(get(wikiSummary + java.net.URLEncoder.encode(key, "UTF-8").replace("+", "_")) ?: "{}") }.getOrNull() ?: continue
            if (o.optString("type") == "disambiguation") continue
            if (!TopicFocus.about(o.optString("title") + " " + key.replace('_', ' ') + " " + o.optString("extract") + ".", topic)) continue
            val url = o.optJSONObject("content_urls")?.optJSONObject("desktop")?.optString("page").orEmpty()
            sentences(o.optString("extract")).forEach { out += Note(it, url, "Wikipedia") }
        }
        return out
    }

    private fun hackerNews(q: String): List<Note> {
        val url = hn.toHttpUrl().newBuilder().addQueryParameter("query", q).addQueryParameter("tags", "story")
            .addQueryParameter("hitsPerPage", "6").build().toString()
        val hits = JSONObject(get(url) ?: return emptyList()).optJSONArray("hits") ?: return emptyList()
        return (0 until hits.length()).mapNotNull { hits.optJSONObject(it) }.filter { it.optInt("points") >= 20 }.map {
            val date = it.optString("created_at").take(10)
            Note("${it.optString("title").trim()} (Hacker News, $date)", it.optString("url").ifBlank { "https://news.ycombinator.com/item?id=${it.optString("objectID")}" }, "Hacker News")
        }
    }

    private fun searx(q: String): List<Note> {
        if (searxUrl.isBlank()) return emptyList()
        val url = (searxUrl.trimEnd('/') + "/search").toHttpUrl().newBuilder().addQueryParameter("q", q)
            .addQueryParameter("format", "json").addQueryParameter("language", "en").build().toString()
        val results = JSONObject(get(url, "application/json") ?: return emptyList()).optJSONArray("results") ?: return emptyList()
        return (0 until minOf(8, results.length())).mapNotNull { results.optJSONObject(it) }.map {
            Note(clean(it.optString("content")).take(300), it.optString("url"), "SearXNG")
        }
    }

    /** One page read through Jina Reader (keyless): its sentences that carry a number or a topic word. */
    private fun readPage(url: String, q: String): List<Note> {
        val text = get(reader + url, "text/plain") ?: return emptyList()
        return factSentences(text, q).take(3).map { Note(it, url, "page") }
    }

    companion object {
        const val SEARCH_MS = 8_000L
        const val READ_MS = 7_000L
        /** The whole research step stays inside this, so the script's speed lock holds. */
        const val BUDGET_MS = SEARCH_MS + READ_MS
        const val READ_PAGES = 3
        const val MAX_NOTES = 24

        private val STOP = setOf("why", "how", "what", "the", "a", "an", "is", "are", "of", "to", "in", "and", "for", "does", "do", "with", "on", "this", "that", "your", "you", "it", "its", "make", "makes")

        /** The search words of a topic ("why octopuses have three hearts" → "octopuses have three hearts"). */
        fun query(topic: String): String = topic.replace(Regex("[^\\p{L}\\p{M}\\p{N}\\u200C\\u200D .'-]"), " ").split(Regex("\\s+"))
            .filter { it.isNotBlank() }.dropWhile { it.lowercase(Locale.ROOT) in STOP }.joinToString(" ").take(120).trim()

        fun clean(s: String): String = s.replace(Regex("<[^>]+>"), " ").replace("&amp;", "&").replace("&quot;", "\"")
            .replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace(Regex("\\s+"), " ").trim()

        /** Google News RSS items → "Headline (Outlet, 20 Dec 2026)" with the article link. */
        fun parseNewsRss(xml: String): List<Note> = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(xml).mapNotNull { m ->
            val item = m.groupValues[1]
            fun tag(t: String) = Regex("<$t[^>]*>(.*?)</$t>", RegexOption.DOT_MATCHES_ALL).find(item)?.groupValues?.get(1)
                ?.replace("<![CDATA[", "")?.replace("]]>", "")?.let { clean(it) }.orEmpty()
            val title = tag("title"); val outlet = tag("source")
            // The outlet's own site is a short, real source; Google's redirect link (~200 chars) eats the research room.
            val link = Regex("<source[^>]*url=\"([^\"]+)\"").find(item)?.groupValues?.get(1)?.takeIf { it.startsWith("http") } ?: tag("link")
            val date = tag("pubDate").split(" ").drop(1).take(3).joinToString(" ")
            val time = runCatching { java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).parse(tag("pubDate"))?.time }.getOrNull() ?: 0L
            if (title.isBlank() || link.isBlank()) null
            else time to Note("${title.removeSuffix(" - $outlet").trim()} (${listOf(outlet, date).filter { it.isNotBlank() }.joinToString(", ")})", link, outlet.ifBlank { "Google News" })
        }.take(12).toList().sortedByDescending { it.first }.map { it.second }.take(8)  // the most relevant 12, newest first

        fun sentences(text: String): List<String> = clean(text).split(Regex("(?<=[.!?।])\\s+"))
            .map { it.trim() }.filter { it.length in 30..260 }

        /** Sentences from a page that are worth a script: a number or two topic words, no menus or cookie banners. */
        fun factSentences(text: String, q: String): List<String> {
            val words = q.lowercase(Locale.ROOT).split(" ").filter { it.length > 3 && it !in STOP }
            return sentences(text.replace(Regex("\\[[^\\]]*]\\([^)]*\\)"), " ").replace(Regex("[#*_>|]+"), " "))
                .filter { s -> val l = s.lowercase(Locale.ROOT); !l.contains("cookie") && !l.contains("subscribe") && !l.contains("sign in") }
                .filter { s -> val l = s.lowercase(Locale.ROOT); Regex("\\d").containsMatchIn(s) || words.count { l.contains(it) } >= 2 }
                .distinct()
        }
    }
}
