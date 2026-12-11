package com.nmsd.clipforge.ai

import com.nmsd.clipforge.data.CaptionLine
import com.nmsd.clipforge.data.EmojiMoment
import com.nmsd.clipforge.data.Languages
import com.nmsd.clipforge.data.Word
import kotlinx.serialization.Serializable
import java.io.File

@Serializable data class TWord(val t: String = "", val s: Double = 0.0, val e: Double = 0.0)
@Serializable data class TSeg(val text: String = "", val s: Double = 0.0, val e: Double = 0.0)
@Serializable data class TEmoji(val s: Double = 0.0, val emoji: String = "")
@Serializable data class TranscriptionResult(
    val language: String = "",
    val words: List<TWord> = emptyList(),
    val emphasis_words: List<String> = emptyList(),
    val emoji_moments: List<TEmoji> = emptyList(),
    val translated_segments: List<TSeg> = emptyList(),
)

data class CaptionResult(val lines: List<CaptionLine>, val emojis: List<EmojiMoment>, val language: String)

/**
 * Word-timed, optionally translated captions for one clip.
 * Path A (best timing): Groq Whisper words -> Gemini enrichment (emphasis, emoji, translation)
 * Path B (Gemini only): Gemini listens to the clip audio and returns words + extras in one call.
 */
class CaptionService(private val gemini: GeminiClient, private val groq: GroqClient?) {

    private fun schema(translate: Boolean, includeWords: Boolean) = Schema.obj(
        buildList {
            if (includeWords) { add("language"); add("words") }
            add("emphasis_words"); add("emoji_moments")
            if (translate) add("translated_segments")
        },
        *buildList {
            if (includeWords) {
                add("language" to Schema.str("ISO 639-1 code of the spoken language"))
                add("words" to Schema.arr(Schema.obj(listOf("t", "s", "e"), "t" to Schema.str(), "s" to Schema.num(), "e" to Schema.num())))
            }
            add("emphasis_words" to Schema.arr(Schema.str()))
            add("emoji_moments" to Schema.arr(Schema.obj(listOf("s", "emoji"), "s" to Schema.num(), "emoji" to Schema.str())))
            if (translate) add("translated_segments" to Schema.arr(Schema.obj(listOf("text", "s", "e"), "text" to Schema.str(), "s" to Schema.num(), "e" to Schema.num())))
        }.toTypedArray(),
    )

    suspend fun captions(audio: File, targetLang: String, videoLang: String?, maxWordsPerLine: Int): CaptionResult {
        val translate = targetLang != "auto" && !Languages.sameLanguage(targetLang, videoLang)
        val targetName = if (translate) Languages.name(targetLang) else null

        val result: TranscriptionResult = if (groq != null) {
            val tr = groq.transcribe(audio, videoLang)
            val spokenLang = tr.language ?: videoLang ?: ""
            val needTranslate = targetLang != "auto" && !Languages.sameLanguage(targetLang, spokenLang)
            val words = tr.words.map { TWord(it.word, it.start, it.end) }
            val listing = words.joinToString(" ") { "${it.t}@${"%.2f".format(it.s)}-${"%.2f".format(it.e)}" }
            val extras = runCatching {
                val txt = gemini.generate(
                    listOf(GeminiClient.textPart(Prompts.enrichPrompt(listing, Languages.name(targetLang), needTranslate))),
                    schema = schema(needTranslate, includeWords = false), temperature = 0.4,
                )
                Http.json.decodeFromString<TranscriptionResult>(cleanJson(txt))
            }.getOrElse { TranscriptionResult() }
            extras.copy(language = spokenLang, words = words)
        } else {
            val bytes = audio.readBytes()
            suspend fun ask(mime: String) = gemini.generate(
                listOf(GeminiClient.inlinePart(bytes, mime), GeminiClient.textPart(Prompts.transcriptionPrompt(targetName, translate))),
                schema = schema(translate, includeWords = true), temperature = 0.2,
            )
            // The clip audio is AAC in an MP4 container; fall back to the video MIME if audio/mp4 is rejected.
            val txt = try { ask("audio/mp4") } catch (e: ApiException) { if (e.code == 400) ask("video/mp4") else throw e }
            Http.json.decodeFromString<TranscriptionResult>(cleanJson(txt))
        }

        val useTranslation = result.translated_segments.isNotEmpty() &&
            targetLang != "auto" && !Languages.sameLanguage(targetLang, result.language)
        val lang = if (useTranslation) targetLang else result.language.ifBlank { videoLang ?: "en" }
        val emphasis = result.emphasis_words.flatMap { normalize(it).split(' ') }.filter { it.length > 1 }.toSet()

        val words: List<Word> = if (useTranslation) {
            result.translated_segments.flatMap { spreadSegment(it, lang) }
        } else {
            result.words.filter { it.t.isNotBlank() }.map { Word(it.t.trim(), it.s, maxOf(it.e, it.s + 0.08)) }
        }.map { it.copy(emphasis = normalize(it.text) in emphasis) }

        val lines = buildLines(fixTimeline(words), maxWordsPerLine, lang)
        val emojis = result.emoji_moments.filter { it.emoji.isNotBlank() }.map { EmojiMoment(it.s, it.emoji.take(8)) }
        return CaptionResult(lines, emojis, lang)
    }

    private fun normalize(s: String) = s.lowercase().trim().trim { !it.isLetterOrDigit() }

    /** Distributes a translated phrase's duration across its words by character length. */
    private fun spreadSegment(seg: TSeg, lang: String): List<Word> {
        val tokens: List<String> = if (Languages.isUnspaced(lang)) {
            seg.text.replace(" ", "").chunked(if (lang == "th") 6 else 4)
        } else seg.text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val span = (seg.e - seg.s).coerceAtLeast(0.3)
        val totalChars = tokens.sumOf { it.length + 1 }.toDouble()
        var t = seg.s
        return tokens.map { tok ->
            val d = span * (tok.length + 1) / totalChars
            Word(tok, t, t + d).also { t += d }
        }
    }

    /** Ensures monotonic, non-overlapping word times. */
    private fun fixTimeline(words: List<Word>): List<Word> {
        val out = ArrayList<Word>(words.size)
        var last = 0.0
        for (w in words.sortedBy { it.start }) {
            val s = maxOf(w.start, last)
            val e = maxOf(w.end, s + 0.06)
            out += w.copy(start = s, end = e)
            last = s
        }
        return out
    }

    companion object {
        private val breakers = setOf('.', '!', '?', ',', ';', ':', '،', '؟', '।', '。', '！', '？', '，')

        /** Groups words into short punchy on-screen lines (2-6 words) like viral captions. */
        fun buildLines(words: List<Word>, maxWords: Int, lang: String): List<CaptionLine> {
            val maxChars = if (Languages.isUnspaced(lang)) 12 else 22
            val lines = mutableListOf<CaptionLine>()
            var cur = mutableListOf<Word>()
            fun flush() { if (cur.isNotEmpty()) { lines += CaptionLine(cur.toList()); cur = mutableListOf() } }
            for ((i, w) in words.withIndex()) {
                val chars = cur.sumOf { it.text.length + 1 } + w.text.length
                val gap = if (cur.isEmpty()) 0.0 else w.start - cur.last().end
                if (cur.isNotEmpty() && (cur.size >= maxWords || chars > maxChars || gap > 0.6)) flush()
                cur += w
                val endsSentence = w.text.lastOrNull()?.let { it in breakers } == true
                val nextGap = words.getOrNull(i + 1)?.let { it.start - w.end } ?: 0.0
                if (endsSentence && cur.size >= 2 || nextGap > 0.8) flush()
            }
            flush()
            // Hold each line on screen until the next starts (if the pause is short) to avoid flicker.
            return lines.mapIndexed { i, l ->
                val next = lines.getOrNull(i + 1) ?: return@mapIndexed l
                val gap = next.start - l.end
                if (gap in 0.0..0.5) {
                    val ws = l.words.toMutableList()
                    ws[ws.lastIndex] = ws.last().copy(end = next.start)
                    CaptionLine(ws)
                } else l
            }
        }
    }
}
