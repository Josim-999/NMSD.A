package com.videostudio.app.voice

import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 3.31 (Fun Video Studio): every skit character speaks in their own natural Microsoft neural voice (the reference reels
 * give each character a different voice). Each line is recorded with its speaker's voice and the MP3 pieces are joined
 * into one track: Edge sends 48 kbit/s mono MP3, so pieces join frame by frame and the timings stay exact
 * (seconds = bytes * 8 / 48000). Multilingual voices first, so the same characters can speak the dubbed languages.
 */
object CastVoices {
    private val MALE = listOf("en-US-AndrewMultilingualNeural", "en-US-BrianMultilingualNeural", "en-US-ChristopherNeural")
    private val FEMALE = listOf("en-US-AvaMultilingualNeural", "en-US-EmmaMultilingualNeural", "en-US-JennyNeural")
    private const val KID_GIRL = "en-US-AnaNeural"
    private const val OLD_MAN = "en-US-DavisNeural"

    /** 3.33: desi skits (Hindi lines): the natural Hindi voices first, then multilingual voices that read Hindi too. */
    private val MALE_HI = listOf("hi-IN-MadhurNeural", "en-US-AndrewMultilingualNeural", "en-US-BrianMultilingualNeural")
    private val FEMALE_HI = listOf("hi-IN-SwaraNeural", "en-US-AvaMultilingualNeural", "en-US-EmmaMultilingualNeural")

    /** 3.34: a skit written natively in another language (not English, not Hindi): that language's own natural voices first. */
    private fun native(p: Project): com.videostudio.app.ai.ComedyBook.Lang? =
        com.videostudio.app.ai.ComedyBook.langOf(p).takeIf { p.isFun && it.code != "en" && it.code != "hi" }

    /** Voices that can speak any language from text in that language (used for the dubbed tracks). */
    val MULTILINGUAL = setOf("en-US-AndrewMultilingualNeural", "en-US-BrianMultilingualNeural", "en-US-AvaMultilingualNeural", "en-US-EmmaMultilingualNeural")

    /** One distinct voice per character: same-gender characters never share a voice. */
    fun voices(p: Project, multilingualOnly: Boolean = false): List<String> {
        val out = ArrayList<String>()
        for (i in (if (p.cast.isEmpty()) 0 until 2 else p.cast.indices)) {
            val c = FunSkit.character(p, i)
            val pool = when {
                p.isDesi && !multilingualOnly -> if (c.female) FEMALE_HI else MALE_HI
                native(p) != null && !multilingualOnly -> native(p)!!.let { l -> if (c.female) listOf(l.female) + FEMALE_HI.drop(1) else listOf(l.male) + MALE_HI.drop(1) }
                !multilingualOnly && c.female && c.age == "kid" -> listOf(KID_GIRL) + FEMALE
                !multilingualOnly && !c.female && c.age == "old" -> listOf(OLD_MAN) + MALE
                c.female -> FEMALE
                else -> MALE
            }.filter { !multilingualOnly || it in MULTILINGUAL }
            out += pool.firstOrNull { it !in out } ?: pool.first()
        }
        return out
    }

    /** Lines of [p] in its voices, joined into [out]. [lines] replaces the spoken text (a dubbed language). */
    fun record(p: Project, dir: File, rate: String, out: File, lines: List<String>? = null, multilingualOnly: Boolean = false,
               log: (String) -> Unit = {}, cancelled: () -> Boolean = { false }): VoiceResult {
        val cast = voices(p, multilingualOnly)
        val audio = ByteArrayOutputStream()
        val words = ArrayList<Word>()
        var t = 0.0
        for ((i, scene) in p.scenes.withIndex()) {
            if (cancelled()) throw IllegalStateException("Stopped")
            val text = Speech.forVoice((lines?.getOrNull(i) ?: scene.say).trim())
            if (text.isBlank()) continue
            val id = cast.getOrElse(scene.speaker.coerceAtLeast(0)) { cast.first() }
            val piece = File(dir, "line_$i.mp3")
            val r = try { EdgeTts.speak(text, id, rate, piece) } catch (e: Exception) {
                // A voice that fails once is replaced by another natural voice of the same kind (never a robotic one).
                val female = id in FEMALE || id == KID_GIRL || id in FEMALE_HI || id == native(p)?.female
                val other = (if (p.isDesi || native(p) != null) (if (female) FEMALE_HI.drop(1) else MALE_HI.drop(1)) else if (female) FEMALE else MALE).first { it != id }
                log("Voice $id did not answer; using $other for this line.")
                EdgeTts.speak(text, other, rate, piece)
            }
            audio.write(piece.readBytes())
            // The captions follow the written words of the original line; dubbed tracks keep the voice's own timings.
            for (w in r.words) words += Word(w.text, t + w.start, t + w.end)
            t += r.seconds
            piece.delete()
        }
        out.parentFile?.mkdirs()
        out.writeBytes(audio.toByteArray())
        return VoiceResult(out, words, audio.size() * 8.0 / 48000.0, cast.joinToString("+") { it.replace(Regex("^[a-z]{2,3}-[A-Z]{2}-"), "").removeSuffix("Neural") })
    }
}
