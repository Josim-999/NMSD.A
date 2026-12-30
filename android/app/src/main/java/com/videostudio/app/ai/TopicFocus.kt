package com.videostudio.app.ai

import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import java.text.Normalizer
import java.util.Locale

/**
 * 3.57, owner: "one video, one topic" (videos came out with 2-3 topics mixed). Measured live: a search for "Facebook Page
 * Secrets" also returns a trade-secrets court case, an Apple lawsuit and arrests in Hong Kong, and the writer stitched them
 * into one script. So the phone keeps only research about the topic, and cuts a side story that still slips in.
 * Plain word matching: no AI call, no prompt change; the locked script engine is untouched.
 */
object TopicFocus {
    /** Title words that say nothing about the subject ("CV vs Resume: The Shocking Difference" -> cv, resume). */
    private val FILLER = setOf(
        "the", "and", "for", "with", "from", "into", "your", "you", "this", "that", "these", "those", "how", "why", "what", "when", "where", "which", "who",
        "are", "was", "were", "has", "have", "had", "can", "will", "does", "did", "not", "but", "its", "his", "her", "their", "our", "about", "than", "then", "versus",
        "secret", "secrets", "shocking", "difference", "differences", "hidden", "best", "worst", "top", "new", "real", "really", "truth", "fact", "facts", "story",
        "thing", "things", "people", "most", "more", "never", "always", "ever", "every", "nobody", "everyone", "actually", "just", "only", "ultimate", "complete", "full",
        "explained", "guide", "tips", "tricks", "hacks", "ways", "reason", "reasons", "know", "need", "should", "make", "makes", "making", "get", "use", "using",
        "stop", "start", "wrong", "right", "mistake", "mistakes", "amazing", "crazy", "insane", "today", "now", "free", "future", "world", "life", "work", "works", "happens", "happen",
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "hundred", "thousand", "million", "billion",
    )

    /** Everyday words two unrelated scenes can share; they never tie a scene to the topic. */
    private val COMMON = FILLER + setOf(
        "there", "here", "they", "them", "some", "many", "much", "very", "also", "even", "still", "after", "before", "over", "under", "again", "because", "while",
        "could", "would", "might", "must", "been", "being", "said", "says", "like", "take", "takes", "took", "give", "gives", "gave", "come", "comes", "came", "goes", "went",
        "year", "years", "month", "months", "week", "weeks", "days", "hour", "hours", "minute", "minutes", "second", "seconds", "time", "times", "percent", "hundred",
        "thousand", "million", "billion", "one", "two", "three", "four", "five", "first", "last", "next", "part", "mention", "mentions", "turns", "wait", "answer", "question",
        "company", "companies", "another", "other", "others", "same", "without", "through", "until", "around", "between", "against", "already", "almost", "check", "look", "find", "found",
    )

    /** Headlines about a separate case (court, crime, a death): a different story unless the topic is about that. */
    private val OTHER_STORY = Regex("(?i)\\b(sues?|sued|suing|lawsuits?|injunctions?|court|judge|jury|trial|arrest(s|ed)?|charged|convicted|jailed|prison|murder(ed)?|killed|shooting|shot|stabbed|police|sheriff|obituary|dies|died)\\b")

    private val USED_FOR = Regex("(?i)\\b(?:uses|used)\\s+(.{2,40}?)\\s+to\\b")

    private fun plain(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
    private fun tokens(s: String) = plain(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }
    /** "octopuses" and "octopus", "resumes" and "resume" become the same stem. */
    private fun stem(w: String): String = w.removeSuffix("s").let { if (it.length > 6) it.take(6) else it }

    /** The words that name the subject, as stems. Falls back to every longer word when the title is all filler. */
    fun subject(topic: String): List<String> = subjectWords(topic).map { stem(it) }.distinct()

    fun subjectWords(topic: String): List<String> {
        val short = topic.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length == 2 && it.any(Char::isLetter) && it == it.uppercase(Locale.ROOT) }.map { plain(it) }.toSet()
        // A topic typed all in capitals says nothing about which short words are names.
        val caps = topic.none { it.isLowerCase() }
        val all = tokens(topic).filter { it.length >= 3 || (!caps && it in short) }
        return all.filter { it !in FILLER && !it.all(Char::isDigit) }.ifEmpty { all.filter { it.length >= 4 } }.distinct()
    }

    /** How many subject words a text names (whole words by their stem, so "car" is never found in "scarf"). */
    fun coverage(text: String, subject: List<String>): Int {
        val t = tokens(text).map { stem(it) }.toSet()
        return subject.count { it in t }
    }

    /** Research can only be judged for topics written in Latin letters (the sources are English). */
    private fun judgeable(topic: String, subject: List<String>) = subject.isNotEmpty() && topic.any { it in 'a'..'z' || it in 'A'..'Z' }

    /** A headline or page that is about the topic: names enough of the subject and is not some other court or crime story. */
    fun about(text: String, topic: String): Boolean {
        val s = subject(topic)
        if (!judgeable(topic, s)) return true
        // The outlet and date in the closing brackets are not what the story is about ("... (Facebook, 3 Dec 2026)").
        val body = text.replace(Regex("\\s*\\([^()]*\\)\\s*$"), "")
        if (coverage(body, s) < (s.size + 1) / 2) return false
        // "Modder uses ChatGPT to unlock a monitor" is the monitor's story: the subject is only the tool in it.
        USED_FOR.find(body)?.let { if (coverage(it.groupValues[1], s) > 0) return false }
        return !OTHER_STORY.containsMatchIn(body) || OTHER_STORY.containsMatchIn(topic)
    }

    /** The most on-topic first (stable, so newest stays first among equals). */
    fun <T> best(items: List<T>, topic: String, text: (T) -> String): List<T> {
        val s = subject(topic)
        return items.filter { about(text(it), topic) }.sortedByDescending { coverage(text(it), s) }
    }

    /**
     * Cuts a second story out of a finished script. Scenes are tied together by the words they share and by carrying on
     * ("It…", "They…") from the line before; everything tied to the hook, the ending or the topic stays. What is left over
     * goes only when it names somebody or something the rest of the video never mentions. Never the hook, the ending or
     * the poll, and at least 5 scenes and 60% stay, else nothing changes. Returns the lines taken out.
     */
    fun dropSideStories(p: Project): List<String> {
        val scenes = p.scenes
        if (scenes.size < 6) return emptyList()
        val subj = (subject(p.topic) + subject(p.title)).distinct()
        if (!judgeable(p.topic, subj)) return emptyList()
        fun all(s: Scene) = listOf(s.say, s.text, s.brand, s.label, s.wiki, s.query).plus(s.items).joinToString(" ")
        val stems = scenes.map { s -> tokens(all(s)).filter { it.length >= 4 && it !in COMMON }.map { stem(it) }.toSet() }
        fun poll(s: Scene) = s.type == "question" && s.items.size >= 2
        val keep = BooleanArray(scenes.size) { it == 0 || it == scenes.lastIndex || coverage(all(scenes[it]), subj) > 0 }
        do {
            var grew = false
            for (i in scenes.indices) if (!keep[i]) {
                val tied = scenes.indices.any { keep[it] && stems[i].intersect(stems[it]).isNotEmpty() } || (carriesOn(scenes[i].say) && keep[i - 1])
                if (tied) { keep[i] = true; grew = true }
            }
        } while (grew)
        // A run of leftover scenes is one side story; it goes only when it brings in a new name.
        val known = tokens(p.topic + " " + p.title + " " + scenes.indices.filter { keep[it] }.joinToString(" ") { all(scenes[it]) }).toSet()
        val out = LinkedHashSet<Int>()
        var i = 0
        while (i < scenes.size) {
            if (keep[i]) { i++; continue }
            var j = i
            while (j + 1 < scenes.size && !keep[j + 1]) j++
            if ((i..j).any { k -> names(scenes[k]).any { n -> tokens(n).none { it in known } } }) for (k in i..j) if (!poll(scenes[k])) out += k
            i = j + 1
        }
        val left = scenes.size - out.size
        if (out.isEmpty() || left < 5 || left < scenes.size * 0.6) return emptyList()
        p.scenes = scenes.filterIndexed { k, _ -> k !in out }.toMutableList()
        return out.map { scenes[it].say }
    }

    /** A line that goes on about whoever the line before named. */
    private val CARRIES_BN = Regex("^\\W*(?:(?:আর|কিন্তু|তাই|তখন|এবার|তবে|এবং)\\s+)?(?:এটা|এটি|এগুলো|এরা|এর|এতে|এই|সে|সেটা|সেটি|সেই|ও|তিনি|তার|তাঁর|তারা|তাদের|তাকে|ওটা|এখানে|সেখানে)(?![\\p{L}\\p{M}])")
    private fun carriesOn(say: String) = CARRIES_BN.containsMatchIn(say) || Regex("(?i)^\\W*(?:(?:and|but|so|then|now)\\s+)?(?:he|she|it|they|his|her|their|its|this|that|these|those)\\b").containsMatchIn(say)

    /** Names in a scene: its company, its Wikipedia subject, and capitalised words that do not start a sentence. */
    private fun names(s: Scene): List<String> = (listOf(s.brand, s.wiki) +
        Regex("(?<![.!?:]\\s)(?<=\\s)\\p{Lu}[\\p{L}\\p{N}]{2,}").findAll(s.say).map { it.value }).filter { it.isNotBlank() }
}
