package com.videostudio.app.voice

import com.videostudio.app.ai.Bangla
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * 3.58, owner: "the voice must be very genuine, human speaking language". The free Bangla voices read a whole script in one
 * even tone. A person does not: a question rises, "কিন্তু..." slows down, a short line lands and is followed by a breath.
 * So every sentence is recorded by itself with its own pace and pitch, the long silence after it is cut to a natural
 * pause, and the takes are joined. Word times come from the voice, so the captions stay exact. If any sentence
 * fails, the script is recorded in one go as before.
 */
object BanglaVoice {
    data class Take(val text: String, val rate: Int, val pitch: Int, val pause: Double)

    private val TURN = Regex("^(?:কিন্তু|অথচ|তবে|আসলে|এবার|অবাক|আর এখানেই)(?![\\p{L}\\p{M}])")

    /** The script as spoken takes. Small moves only: big jumps in pitch sound like different people. */
    fun plan(text: String): List<Take> {
        val lines = ArrayList<String>()
        for (s in text.trim().split(Regex("(?<=[।.?!…])\\s+")).map { it.trim() }.filter { it.isNotEmpty() }) {
            // "3." or a lone word is no sentence of its own.
            if (lines.isNotEmpty() && (words(s) < 2 || words(lines.last()) < 2)) lines[lines.lastIndex] = lines.last() + " " + s else lines += s
        }
        return lines.mapIndexed { i, s ->
            when {
                i == lines.lastIndex -> Take(s, 0, 3, 0.45)
                s.endsWith("?") -> Take(s, 0, 7, 0.42)
                i == 0 -> Take(s, 5, 5, 0.32)
                TURN.containsMatchIn(s) -> Take(s, -4, 3, 0.34)
                words(s) <= 4 -> Take(s, -3, -2, 0.36)
                else -> listOf(Take(s, 3, 0, 0.26), Take(s, 0, -3, 0.30), Take(s, 2, 2, 0.26))[i % 3]
            }
        }
    }

    private fun words(s: String) = s.split(Regex("\\s+")).count { it.isNotBlank() }

    fun speak(text: String, voice: String, rate: String, out: File, record: (String, String, String, String, File) -> VoiceResult = ::edge): VoiceResult {
        val takes = plan(text)
        val lively = if (!Bangla.has(text) || takes.size < 2) null else runCatching { joined(takes, voice, rate, out, record) }.getOrNull()
        return lively ?: record(text, voice, rate, "+0Hz", out)
    }

    private fun edge(text: String, voice: String, rate: String, pitch: String, out: File) =
        EdgeTts.speak(text, voice, rate, out, pitch = pitch)

    private fun joined(takes: List<Take>, voice: String, rate: String, out: File, record: (String, String, String, String, File) -> VoiceResult): VoiceResult {
        val base = rate.trim().removeSuffix("%").toIntOrNull() ?: 0
        fun signed(n: Int) = if (n >= 0) "+$n" else "$n"
        val pool = Executors.newFixedThreadPool(3)
        val files = takes.indices.map { File(out.path + ".take$it") }
        try {
            val jobs = takes.mapIndexed { i, t -> pool.submit(Callable { record(t.text, voice, signed(base + t.rate) + "%", signed(t.pitch) + "Hz", files[i]) }) }
            val audio = ByteArrayOutputStream(); val words = ArrayList<Word>(); var at = 0.0
            jobs.forEachIndexed { i, j ->
                val r = j.get()
                if (r.words.isEmpty()) throw VoiceError("no word times")
                val mp3 = files[i].readBytes()
                // Cut only between MP3 frames (24 ms each), in the silence after the last word.
                val keep = minOf(mp3.size, ((r.words.last().end + takes[i].pause) / FRAME_SEC).toInt() * FRAME_BYTES)
                r.words.forEach { words += Word(it.text, it.start + at, it.end + at) }
                audio.write(mp3, 0, keep)
                at += keep / FRAME_BYTES * FRAME_SEC
            }
            out.writeBytes(audio.toByteArray())
            return VoiceResult(out, words, at, voice)
        } finally {
            pool.shutdownNow(); files.forEach { it.delete() }
        }
    }

    /** 48 kbit/s, 24 kHz mono MP3: 576 samples (24 ms) in 144 bytes. */
    private const val FRAME_BYTES = 144
    private const val FRAME_SEC = 0.024
}
