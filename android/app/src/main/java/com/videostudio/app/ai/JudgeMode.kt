package com.videostudio.app.ai

import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene

/**
 * The audience is the judge in every video (owner's rule, 3.17): a "You be the judge" A/B poll in the middle and an
 * A/B verdict at the end. The AI is asked for both; when it leaves one out, this builds it from the script's own
 * question (never inventing a claim): "Smart move or big mistake?" -> A "Smart move" / B "Big mistake", otherwise
 * Yes / No.
 */
object JudgeMode {
    /** Scene types that carry a picture, logo or data: never turned into a poll card. */
    private val KEEP = setOf("photo", "logo", "chart", "stat", "list", "steps", "tier", "map", "compare", "timeline", "hook")
    private val LEAD = Regex("^(so|but|and|then|now)?\\s*(was|is|were|are|did|does|do|should|would|could|will|can|has|have)\\s+(it|that|this|they|he|she|we|you|he)?\\s*", RegexOption.IGNORE_CASE)

    /** Two opposite 1-4 word answers for [question]. */
    fun answers(question: String): Pair<String, String> {
        if (Bangla.has(question)) return banglaAnswers(question)
        val q = question.trim().trimEnd('?', '!', '.', ' ')
        val parts = q.split(Regex("\\s+or\\s+", RegexOption.IGNORE_CASE))
        if (parts.size == 2) {
            val left = parts[0].replace(LEAD, "").split(Regex("\\s+")).filter { it.isNotBlank() }.takeLast(4).joinToString(" ")
            val right = parts[1].split(Regex("\\s+")).filter { it.isNotBlank() }.take(4).joinToString(" ")
            if (left.isNotBlank() && right.isNotBlank() && !left.equals(right, true)) return cap(left) to cap(right)
        }
        return "Yes" to "No"
    }

    /** "এটা কি বুদ্ধিমানের কাজ, নাকি বোকামি?" -> "বুদ্ধিমানের কাজ" / "বোকামি"; otherwise হ্যাঁ / না. */
    private fun banglaAnswers(question: String): Pair<String, String> {
        val parts = question.trim().trimEnd('?', '!', '।', '.', ' ').split(Regex("[,\\s]+(?:নাকি|না কি|অথবা|কিংবা)\\s+"))
        if (parts.size == 2) {
            val left = parts[0].split(Regex("[,।]\\s*|\\s+(?:কি|কী)\\s+")).last().trim().split(Regex("\\s+")).filter { it.isNotBlank() }.takeLast(3).joinToString(" ")
            val right = parts[1].split(Regex("\\s+")).filter { it.isNotBlank() }.take(4).joinToString(" ")
            if (left.isNotBlank() && right.isNotBlank() && left != right) return Bangla.cut(left, 28) to Bangla.cut(right, 28)
        }
        return "হ্যাঁ" to "না"
    }

    private fun cap(s: String) = s.trim().replaceFirstChar { it.uppercaseChar() }.take(28)
    private fun words(s: String) = s.trim().split(Regex("\\s+")).count { it.isNotBlank() }

    /** The on-screen question of a scene: its text if that is a question, else its last spoken question (both <= 9 words). */
    private fun questionOf(s: Scene): String? {
        if (s.text.trim().endsWith("?") && words(s.text) <= 9) return s.text.trim()
        val last = Regex("[^.!?।]*\\?").findAll(s.say).lastOrNull()?.value?.trim() ?: return null
        return last.takeIf { words(it) in 2..9 }
    }

    private fun middle(p: Project) = (p.scenes.size * 0.3).toInt().coerceAtLeast(1) until (p.scenes.size * 0.75).toInt().coerceAtLeast(2).coerceAtMost(p.scenes.size - 1)

    fun hasPoll(p: Project) = p.scenes.withIndex().any { (i, s) -> i in middle(p) && s.type == "question" && s.items.size >= 2 }
    fun hasVerdict(p: Project) = p.scenes.lastOrNull()?.let { it.type == "outro" && it.items.size >= 2 } == true

    /** Adds the judge poll and the verdict where the script left them out; returns what it added. */
    fun ensure(p: Project): List<String> {
        val added = ArrayList<String>()
        if (p.scenes.size < 4) return added
        if (!hasPoll(p)) {
            val pick = middle(p).map { it to p.scenes[it] }
                .filter { (_, s) -> s.type == "question" || s.type !in KEEP }
                .mapNotNull { (i, s) -> questionOf(s)?.let { Triple(i, s, it) } }
                .minByOrNull { (i, s, _) -> (if (s.type == "question") 0 else 100) + kotlin.math.abs(i - p.scenes.size / 2) }
            if (pick != null) {
                val (_, s, q) = pick
                s.type = "question"; s.text = q
                s.items = answers(q).toList()
                added += "judge poll"
            }
        }
        if (!hasVerdict(p)) {
            val last = p.scenes.last()
            val q = p.commentQuestion.trim().takeIf { it.endsWith("?") && words(it) <= 9 } ?: questionOf(last)
            if (q != null && (last.type == "outro" || last.type !in KEEP)) {
                last.type = "outro"; last.text = q
                last.items = answers(q).toList()
                if (p.commentQuestion.isBlank()) p.commentQuestion = q
                added += "verdict"
            }
        }
        return added
    }

    /**
     * 3.26: the ending's question card must not repeat the mid-video poll card (seen live: both "Autonomous future or
     * loop trap?", which the content gate rejects as a repeat). The ending then asks for the final verdict instead.
     */
    fun distinctEnding(p: Project): Boolean {
        val last = p.scenes.lastOrNull()?.takeIf { it.type == "outro" } ?: return false
        fun norm(s: String) = s.lowercase().replace(if (Bangla.has(s)) Regex("[^\\p{L}\\p{M}\\p{N} ]") else Regex("[^a-z0-9 ]"), "").trim()
        if (last.text.isBlank() || p.scenes.dropLast(1).none { norm(it.text) == norm(last.text) }) return false
        last.text = if (Bangla.isOn(p)) "আপনার শেষ রায় কী?" else "Your final verdict?"
        return true
    }

    /** Editor notes when a part of the judge structure is still missing. */
    fun advice(p: Project): List<String> {
        if (p.scenes.size < 4) return emptyList()
        val out = ArrayList<String>()
        if (!hasPoll(p)) out += "Make the viewer the judge: around the middle add a \"question\" scene (one short spoken question about this story) with \"items\" holding two opposite 1-4 word answers."
        if (!hasVerdict(p)) out += "End with the verdict: the last scene is type \"outro\" whose on-screen text is the closing judge question, and \"verdict\" holds two opposite answers."
        return out
    }
}
