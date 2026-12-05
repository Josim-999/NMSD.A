package com.videostudio.app.ai

import org.json.JSONArray

/**
 * 3.30 (owner: "multi-language, so anyone can select the language, like on the Facebook page"): the video's title,
 * description and spoken lines in other languages, in ONE AI call after the video is made (never during the script,
 * so script speed is untouched). Free Gemini keys first, the paid key last. YouTube then shows viewers the title and
 * description in their own language and lets them pick subtitles in their language.
 */
object Translate {
    data class Version(val title: String, val description: String, val lines: List<String>)

    /** Language code -> name. The most-spoken languages of YouTube's audience after English. */
    val LANGUAGES = linkedMapOf(
        "es" to "Spanish", "hi" to "Hindi", "pt" to "Portuguese", "ar" to "Arabic", "fr" to "French",
        "id" to "Indonesian", "bn" to "Bengali", "de" to "German", "ru" to "Russian", "ja" to "Japanese",
        "tr" to "Turkish", "vi" to "Vietnamese", "ur" to "Urdu", "ko" to "Korean", "it" to "Italian",
    )
    val DEFAULT = listOf("es", "hi", "pt", "ar", "fr", "id", "bn", "de")

    fun prompt(title: String, description: String, lines: List<String>, langs: List<String>): String = """
Translate this short video's title, description and narration lines into: ${langs.joinToString { "${LANGUAGES[it] ?: it} ($it)" }}.
Rules: natural, native-sounding wording a creator in that country would use; keep names of people, companies, apps and
products exactly as written; keep numbers exact; keep hashtags in English; keep each line short; the same number of
lines, in the same order.
Answer only JSON: {"<code>": {"title": "...", "description": "...", "lines": ["...", ...]}, ...}

TITLE: ${title.take(100)}
DESCRIPTION: ${description.take(1500)}
LINES:
${lines.mapIndexed { i, l -> "${i + 1}. ${l.trim()}" }.joinToString("\n")}
""".trim()

    /** Reads the AI's answer; a language with the wrong number of lines keeps its title and description only. */
    fun parse(text: String, langs: List<String>, lineCount: Int): Map<String, Version> {
        val o = runCatching { extractJson(text) }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, Version>()
        for (code in langs) {
            val v = o.optJSONObject(code) ?: continue
            val title = v.optString("title").trim()
            if (title.isBlank()) continue
            val arr = v.optJSONArray("lines") ?: JSONArray()
            val lines = (0 until arr.length()).map { arr.optString(it).trim() }
            out[code] = Version(title.take(100), v.optString("description").trim().take(5000), if (lines.size == lineCount) lines else emptyList())
        }
        return out
    }

    /** One call: free Gemini keys first, the paid key last. Empty map when no AI answers (the upload goes on in English). */
    fun run(freeKeys: List<String>, paidKey: String, title: String, description: String, lines: List<String>, langs: List<String>,
            log: (String) -> Unit = {}): Map<String, Version> {
        if (langs.isEmpty()) return emptyMap()
        val prompt = prompt(title, description, lines, langs)
        val keys = freeKeys.mapIndexed { i, k -> Gemini(k, notice = {}, strict = true, maxWaitMs = 0, scope = "free${i + 1}") } +
            listOfNotNull(paidKey.takeIf { it.isNotBlank() }?.let { Gemini(it, notice = {}, strict = true, maxWaitMs = 8_000) })
        for (g in keys) {
            val r = runCatching { g.generate(prompt, "gemini-3.8-flash", json = true, fallbacks = listOf("gemini-flash-latest", "gemini-2.5-flash"), thinking = "low") }
                .onFailure { log("Translation: ${it.message?.take(60)}; next…") }.getOrNull() ?: continue
            val out = parse(r.text, langs, lines.size)
            if (out.isNotEmpty()) return out
        }
        return emptyMap()
    }

    /** SubRip subtitles: one cue per scene, timed by the voice. */
    fun srt(lines: List<String>, spans: List<Pair<Double, Double>>): String {
        fun ts(t: Double): String {
            val ms = (t.coerceAtLeast(0.0) * 1000).toLong()
            return "%02d:%02d:%02d,%03d".format(ms / 3_600_000, ms / 60_000 % 60, ms / 1000 % 60, ms % 1000)
        }
        val sb = StringBuilder(); var n = 0
        for ((i, line) in lines.withIndex()) {
            val (a, b) = spans.getOrNull(i) ?: continue
            if (line.isBlank() || b <= a) continue
            sb.append(++n).append('\n').append(ts(a)).append(" --> ").append(ts(b)).append('\n').append(line.trim()).append("\n\n")
        }
        return sb.toString()
    }

    /** Scene times saved by the render (spans.json): [[start, end], ...]. */
    fun readSpans(json: String): List<Pair<Double, Double>> = runCatching {
        val a = JSONArray(json); (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getDouble(0) to p.getDouble(1) } }
    }.getOrDefault(emptyList())

    fun writeSpans(spans: List<Pair<Double, Double>>): String = JSONArray(spans.map { JSONArray().put(it.first).put(it.second) }).toString()
}
