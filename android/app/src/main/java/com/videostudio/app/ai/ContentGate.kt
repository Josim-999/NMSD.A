package com.videostudio.app.ai

import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import java.util.Locale

/**
 * The last check before a video is made (3.9, from the specialist's audit). Every rule here protects
 * the channel's reputation; a script that breaks one is never rendered or posted. The AI studio gets the
 * list and fixes it; if it still fails, the video is stopped with the reasons.
 */
object ContentGate {
    /** Words a complete phrase never ends on ("This period is sometimes", "Scale AI, Inc. is"). */
    private val DANGLING = setOf(
        "is", "are", "was", "were", "be", "been", "being", "include", "includes", "including", "the", "a", "an", "of", "to",
        "and", "or", "but", "nor", "sometimes", "with", "for", "by", "in", "on", "at", "that", "which", "who", "whose", "its",
        "their", "his", "her", "our", "your", "my", "as", "from", "into", "than", "because", "so", "very", "when", "while", "if",
        "has", "have", "had", "can", "will", "would", "could", "should", "may", "might", "must", "about", "such", "also", "then",
        "where", "whether", "although", "though", "since", "until", "unless", "via", "per", "like", "just", "only", "both", "each",
        "এবং", "ও", "বা", "অথবা", "কিংবা", "কিন্তু", "কারণ", "যদি", "যেন", "যখন", "অথচ", "এর",
    )

    /** Endings that leave the viewer hanging ("And that is exactly why."). */
    private val DANGLING_END = Regex("(?i)\\b(exactly why|that'?s why|that is why|which is why|this is why|because|which means|and|but|so|or)\\W*$")

    /** Encyclopedia / corporate-bio sentences ("Scale AI, Inc. is an American ... company based in San Francisco"). */
    private val BIO = Regex("(?i)\\b(inc\\.?|corp\\.?|ltd\\.?|llc)\\s+is\\b|\\bis an? (?:[a-z]+ ){0,6}(?:company|corporation|organization|organisation|startup|firm) (?:based|headquartered|founded)\\b")

    private val GENERIC = setOf(
        "what", "when", "where", "which", "about", "your", "this", "that", "they", "them", "will", "with", "from", "have", "make", "makes",
        "take", "takes", "know", "next", "happens", "happen", "real", "really", "truth", "story", "thing", "things", "people", "most",
        "more", "than", "very", "just", "here", "there", "every", "into", "over", "under", "after", "before", "today", "becoming", "become",
        "secret", "secrets", "nobody", "everyone", "actually", "change", "changing", "changes", "forever", "future", "world", "life",
    )

    fun words(s: String) = s.split(Regex("[^\\p{L}\\p{M}\\p{N}\\u200C\\u200D'%]+")).filter { it.isNotBlank() }

    /** Topic words that identify the subject ("Gemini", "agents", "cybersecurity"), singular-ish. */
    fun topicWords(topic: String): List<String> = Bangla.topicWords(topic) + words(topic).map { it.lowercase(Locale.ROOT) }
        .filter { !Bangla.has(it) && (it.length >= 4 || it.uppercase(Locale.ROOT) == it) && it !in GENERIC }.map { it.removeSuffix("s") }.distinct()

    private fun norm(s: String) = words(s.lowercase(Locale.ROOT)).joinToString(" ")

    /** Word stems that identify the subject, from the topic and the title ("subscriptions" -> "subscr"). */
    fun topicStems(p: Project): List<String> = (topicWords(p.topic) + topicWords(p.title)).map { if (it.length > 6) it.take(6) else it }.distinct()

    private fun mentions(s: Scene, stems: List<String>): Boolean {
        // 3.58: a topic typed in English is found in a Bangla scene by its English search, article and brand.
        val en = if (Bangla.has(s.say)) " " + s.query + " " + s.wiki + " " + Bangla.brandsIn(s.say).joinToString(" ") { it.second } else ""
        val t = (s.say + " " + s.text + " " + s.brand + " " + s.items.joinToString(" ") + en).lowercase(Locale.ROOT).let(Bangla::nfc)
        return stems.any { t.contains(it) }
    }

    /** How many scenes mention the topic. */
    fun topicHits(p: Project): Int { val st = topicStems(p); return if (st.isEmpty()) p.scenes.size else p.scenes.count { mentions(it, st) } }

    /** Things the editor should improve that do not block the video (topic focus). */
    fun advice(p: Project): List<String> {
        val st = topicStems(p)
        if (st.isEmpty() || p.scenes.size < 3) return emptyList()
        val out = ArrayList<String>()
        val hits = topicHits(p)
        if (hits < kotlin.math.ceil(p.scenes.size * 0.3)) out += "Bring the topic (${st.take(3).joinToString("/")}) into more scenes: only $hits of ${p.scenes.size} mention it."
        if (p.scenes.drop(p.scenes.size * 2 / 3).none { mentions(it, st) }) out += "Bring the ending back to the topic (${st.take(3).joinToString("/")})."
        out += JudgeMode.advice(p)
        return out
    }

    /**
     * Speed (3.19): a repeated scene is removed on the spot instead of costing a full AI round (measured: 22 s).
     * Never the hook or the last scene. Returns how many scenes were removed.
     */
    fun dropRepeats(p: Project): Int {
        var removed = 0
        loop@ while (p.scenes.size > 4) {
            val scenes = p.scenes
            for (i in scenes.indices) for (j in i + 1 until scenes.size) {
                val a = scenes[i]; val b = scenes[j]
                val sameText = a.text.isNotBlank() && norm(a.text) == norm(b.text)
                val wa = words(a.say.lowercase(Locale.ROOT)).toSet(); val wb = words(b.say.lowercase(Locale.ROOT)).toSet()
                val overlap = if (wa.size >= 5 && wb.size >= 5) wa.intersect(wb).size.toDouble() / wa.union(wb).size else 0.0
                if (!sameText && overlap < 0.8) continue
                // Never the hook, the last scene or the judge poll (the audience-as-judge rule outranks speed).
                fun keep(k: Int) = k == 0 || k == scenes.lastIndex || (scenes[k].type == "question" && scenes[k].items.size >= 2)
                val drop = when { !keep(j) -> j; !keep(i) -> i; else -> -1 }
                if (drop < 0) continue
                p.scenes = scenes.toMutableList().also { it.removeAt(drop) }
                removed++
                continue@loop
            }
            break
        }
        return removed
    }

    /** Words that are safe to cut from the end of a card ("Reach is falling and"); never "on", "in", "up" ("Turn it on"). */
    private val CUT_END = setOf("the", "a", "an", "of", "and", "or", "but", "nor", "is", "are", "was", "were", "because", "including", "than", "its", "their", "your", "our", "my")

    /**
     * 3.56: small slips are put right on the spot, with no AI: a spoken line with no full stop (the free writers often
     * leave it out, and one such last line used to stop the whole video), a card ending on "and" or ":", a card
     * whose first clause already says it. Only wording that is complete is touched; a line that really is cut off still goes to
     * the AI. Returns how many scenes changed.
     */
    fun tidy(p: Project): Int {
        var changed = if (Bangla.prepare(p)) 1 else 0
        for (s in p.scenes) {
            val before = Triple(s.say, s.text, s.items)
            s.say = finish(s.say, question = s.type == "question" && s.text.trimEnd().endsWith("?"))
            if (s.type != "quote" && s.type != "document") {
                s.text = card(s.text)
                s.items = s.items.map { card(it) }
            }
            if (before != Triple(s.say, s.text, s.items)) changed++
        }
        return changed
    }

    /**
     * 3.56: the last resort when no AI could source a number: the scenes that claim it are taken out, so the video is
     * made without the unproven claim instead of not at all. Never the hook, the last scene or the poll, and only
     * while at least 5 scenes and 60% of the script stay; otherwise nothing changes and the check still stops the video.
     */
    fun dropUnsourced(p: Project): Int {
        val evidence = (p.researchNotes + " " + p.sources.joinToString(" ") { it.claim + " " + it.url }).replace(",", "")
        fun bad(s: Scene) = if (Bangla.isOn(p)) Bangla.unsourced(listOf(s), evidence).isNotEmpty() else ScriptCheck.numbers(listOf(s)).any { evidence.isBlank() || !evidence.contains(it.replace(",", "").removeSuffix("%")) }
        val scenes = p.scenes
        val out = scenes.indices.filter { bad(scenes[it]) }
        if (out.isEmpty() || out.any { it == 0 || it == scenes.lastIndex || (scenes[it].type == "question" && scenes[it].items.size >= 2) }) return 0
        val left = scenes.size - out.size
        if (left < 5 || left < scenes.size * 0.6) return 0
        p.scenes = scenes.filterIndexed { i, _ -> i !in out }.toMutableList()
        return out.size
    }

    private fun finish(line: String, question: Boolean): String {
        val t = line.trim()
        // The mark may sit inside closing quotes or brackets: that line is finished already.
        if (t.isEmpty() || t.trimEnd('"', '\'', '”', '’', ')').lastOrNull() in setOf('.', '!', '?', '…', '।')) return t
        val core = t.trimEnd(',', ';', ':', '-', '–', '—', ' ')
        val last = words(core).lastOrNull()?.lowercase(Locale.ROOT) ?: return t
        if (last in DANGLING || DANGLING_END.containsMatchIn(core)) return t
        return core + if (question) "?" else if (Bangla.line(core)) "।" else "."
    }

    private fun card(text: String): String {
        var t = text.trim()
        if (t.isEmpty() || t.last() in ".!?।") return text
        if (words(t).size > 9) t.split(Regex("[,;:—–]\\s+")).first().trim().takeIf { it != t && words(it).size in 3..9 }?.let { t = it }
        t = t.trimEnd(':', ',', ';', ' ')
        while (words(t).size > 2 && words(t).last().lowercase(Locale.ROOT) in CUT_END) t = t.substringBeforeLast(' ').trimEnd(':', ',', ';', ' ')
        return if (words(t).lastOrNull()?.lowercase(Locale.ROOT) in DANGLING) text else t
    }

    /** Every rule the script breaks, in plain words (empty = ready to make). */
    fun check(p: Project, writer: String = p.writer, builtIn: String = "built-in writer"): List<String> {
        val issues = ArrayList<String>()
        val scenes = p.scenes
        if (writer == builtIn) issues += "The script was written without AI (Wikipedia sentences); it is never made into a video."
        if (scenes.size < 3) { issues += "The script has only ${scenes.size} scenes."; return issues }

        // 1. On-screen text and list items must be complete phrases, short enough to read.
        scenes.forEachIndexed { i, s ->
            val shown = listOf(s.text) + s.items
            for (t in shown.filter { it.isNotBlank() }) {
                // A full question or sentence ("What AI tools do you pay for?") is complete, whatever its last word.
                if (t.trimEnd().endsWith("?") || t.trimEnd().endsWith("!") || t.trimEnd().endsWith(".") || t.trimEnd().endsWith("।")) continue
                val last = words(t).lastOrNull()?.lowercase(Locale.ROOT)?.trim('\'') ?: continue
                if (last in DANGLING || t.trimEnd().endsWith(":") || t.trimEnd().endsWith(",")) issues += "Scene ${i + 1}: on-screen text is cut off (\"$t\"). Use a complete 2-6 word phrase."
            }
            if (s.type !in setOf("quote", "document") && words(s.text).size > 9) issues += "Scene ${i + 1}: on-screen text is too long (${words(s.text).size} words: \"${s.text.take(60)}\"). Use 2-6 words."
            if (BIO.containsMatchIn(s.say)) issues += "Scene ${i + 1}: encyclopedia/company-profile sentence (\"${s.say.take(70)}\"). Tell it as part of the story instead."
        }

        // 2. The last line is a complete sentence, not a dangling clause.
        val end = scenes.last().say.trim()
        if (end.isNotEmpty() && (!end.endsWith(".") && !end.endsWith("!") && !end.endsWith("?") && !end.endsWith("।") || DANGLING_END.containsMatchIn(end.trimEnd('.', '!', '?', ' '))))
            issues += "The last line is cut off (\"${end.takeLast(60)}\"). End with a complete sentence that leads back into the hook."

        // 3. No repeated lines or cards.
        for (i in scenes.indices) for (j in i + 1 until scenes.size) {
            val a = scenes[i]; val b = scenes[j]
            val sameText = a.text.isNotBlank() && norm(a.text) == norm(b.text)
            val wa = words(a.say.lowercase(Locale.ROOT)).toSet(); val wb = words(b.say.lowercase(Locale.ROOT)).toSet()
            val overlap = if (wa.size >= 5 && wb.size >= 5) wa.intersect(wb).size.toDouble() / wa.union(wb).size else 0.0
            if (sameText || overlap >= 0.8) issues += "Scenes ${i + 1} and ${j + 1} repeat the same line or card. Every scene must say something new."
        }

        // 4. Blatant topic drift only (a script that never mentions its subject). Softer drift is advice for the editor.
        if (topicHits(p) == 0) issues += "The script never mentions its topic (${topicStems(p).take(3).joinToString("/")}). Keep every scene about the topic."

        // 5. Facts only: every number must be in the research or the sources.
        val nums = ScriptCheck.numbers(scenes)
        if (nums.isNotEmpty()) {
            val evidence = (p.researchNotes + " " + p.sources.joinToString(" ") { it.claim + " " + it.url }).replace(",", "")
            if (evidence.isBlank()) issues += "Numbers without any research or source (${nums.take(4).joinToString()})."
            else (if (Bangla.isOn(p)) Bangla.unsourced(scenes, evidence) else nums.filter { n -> !evidence.contains(n.replace(",", "").removeSuffix("%")) }).takeIf { it.isNotEmpty() }
                ?.let { issues += "Numbers not found in the research or sources: ${it.take(4).joinToString()}. Use only sourced numbers." }
        }

        // 6. 3.58: a Bangla video speaks Bangla in every line.
        Bangla.foreignLines(p).takeIf { it.isNotEmpty() }?.let { bad -> issues += "Scene ${bad.take(4).joinToString { "${it + 1}" }}: the spoken line is not in Bangla. Write it in natural spoken Bangla (Bengali script)." }
        return issues.distinct()
    }
}
