package com.videostudio.app.data

import java.util.Locale

/**
 * 3.31 (owner: "I don't like to repeat a topic twice"): remembers every topic ever made (kept even when the project is
 * deleted) and spots a new topic that is the same subject in other words, e.g. "How Nvidia became worth 4 trillion" and
 * "Nvidia's 4 trillion valuation explained". Words are compared by stem, ignoring filler like how/why/explained/secret.
 */
object TopicMemory {
    private val STOP = setOf(
        "the", "and", "for", "with", "that", "this", "from", "into", "your", "you", "are", "was", "were", "has", "have", "had",
        "its", "his", "her", "their", "our", "they", "them", "who", "whom", "what", "why", "how", "when", "where", "which",
        "will", "can", "could", "would", "should", "does", "did", "not", "but", "about", "just", "than", "then", "there",
        "here", "all", "any", "out", "off", "over", "under", "more", "most", "very", "really", "actually", "ever", "every",
        "new", "now", "today", "explained", "explain", "explaining", "became", "become", "becomes", "secret", "secrets",
        "truth", "true", "fact", "facts", "story", "behind", "inside", "video", "short", "shorts", "thing", "things", "way",
        "ways", "make", "makes", "made", "use", "uses", "using", "know", "need", "get", "gets", "got", "one", "real",
        "is", "of", "to", "in", "on", "a", "an", "at", "by", "or", "it", "be", "as", "so", "do", "my", "me", "we", "vs",
        "el", "la", "de", "le", "les", "der", "die", "das", "und",
    )

    /** The subject words of a topic, stemmed (first 5 letters) so plurals and tenses match. */
    fun key(topic: String): Set<String> = stems(topic.lowercase(Locale.ROOT))

    private fun stems(text: String): Set<String> =
        Regex("[\\p{L}\\p{N}]+").findAll(text).map { it.value }
            .map { it.lowercase(Locale.ROOT) to it }
            .filter { (w, _) -> w !in STOP && (w.length >= 3 || w.any(Char::isDigit)) }
            .map { (w, _) -> stem(w) }
            .toSet()

    private fun stem(w: String): String {
        if (w.any(Char::isDigit)) return w
        val one = if (w.length > 3 && w.endsWith("s") && !w.endsWith("ss")) w.dropLast(1) else w
        return if (one.length > 5) one.take(5) else one
    }

    /** Names in the topic (capitalised words: Nvidia, Apple, OpenAI), so "Nvidia's 4 trillion" is not "Apple's 4 trillion". */
    fun names(topic: String): Set<String> =
        Regex("[\\p{L}\\p{N}]+").findAll(topic).map { it.value }
            .filter { it.first().isUpperCase() && it.lowercase(Locale.ROOT) !in STOP && it.length >= 2 }
            .map { stem(it.lowercase(Locale.ROOT)) }.toSet()

    /** True when two topics are the same subject: the same key words, or 3 of 4 (75 %) of the shorter one's. */
    fun same(a: String, b: String): Boolean {
        val x = key(a); val y = key(b)
        if (x.isEmpty() || y.isEmpty()) return a.trim().equals(b.trim(), ignoreCase = true) && a.isNotBlank()
        if (x == y) return true
        val nx = names(a); val ny = names(b)
        if (nx.isNotEmpty() && ny.isNotEmpty() && nx.intersect(ny).isEmpty()) return false
        val shared = x.intersect(y).size
        val small = minOf(x.size, y.size)
        return shared >= 2 && shared.toDouble() / small >= 0.75
    }

    /** The earlier topics or titles that this topic repeats (newest first, at most 5). */
    fun repeats(topic: String, history: List<String>): List<String> =
        if (topic.isBlank()) emptyList() else history.filter { it.isNotBlank() && same(topic, it) }.distinct().take(5)

    /** Everything already made: saved history plus the projects still in the app (topics and titles). */
    fun history(settings: Settings, projects: List<Project>): List<String> =
        (projects.flatMap { listOf(it.title, it.topic) } + settings.usedTopics).filter { it.isNotBlank() }.distinct()
}
