package com.videostudio.app.voice

import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 3.31 (Fun Video Studio): every skit character speaks in their own natural Microsoft neural voice (the reference reels
 * give each character a different voice). Each line is recorded with its speaker's voice and the MP3 pieces are joined
 * into one track: Edge sends 48 kbit/s mono MP3, so pieces join frame by frame and the timings stay exact
 * (seconds = bytes * 8 / 48000). Multilingual voices first, so the same characters can speak the dubbed languages.
 *
 * 3.35 (owner: "only one side is speaking; match the voice with the character"):
 * - A skit is NEVER read by one voice: a line whose voice fails is retried with other voices of the same kind
 *   (gender, language), and only if every one fails the video is re-made later by itself (NoNaturalVoice).
 * - Every character has a voice profile that fits them: kids speak higher and a little faster, older people lower and
 *   slower, and two characters of the same kind never sound alike (different voice and pitch).
 * - Every line is acted: shocked lines faster and higher, angry lines faster, sad lines slower and lower, smug lines
 *   slower (the delivery the reference reels' character voices have).
 */
object CastVoices {
    private val MALE = listOf("en-US-AndrewMultilingualNeural", "en-US-BrianMultilingualNeural", "en-US-ChristopherNeural", "en-US-GuyNeural", "en-US-EricNeural")
    private val FEMALE = listOf("en-US-AvaMultilingualNeural", "en-US-EmmaMultilingualNeural", "en-US-JennyNeural", "en-US-AriaNeural", "en-US-MichelleNeural")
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

    /** Every voice that may read character [i]'s lines, best first (its own voice first, then the same kind). */
    private fun pool(p: Project, i: Int, multilingualOnly: Boolean): List<String> {
        val c = FunSkit.character(p, i)
        val l = native(p)
        return when {
            p.isDesi && !multilingualOnly -> if (c.female) FEMALE_HI else MALE_HI
            l != null && !multilingualOnly -> if (c.female) listOf(l.female) + FEMALE_HI.drop(1) else listOf(l.male) + MALE_HI.drop(1)
            !multilingualOnly && c.female && c.age == "kid" -> listOf(KID_GIRL) + FEMALE
            !multilingualOnly && !c.female && c.age == "old" -> listOf(OLD_MAN) + MALE
            c.female -> FEMALE
            else -> MALE
        }.filter { !multilingualOnly || it in MULTILINGUAL }
    }

    /** One distinct voice per character: same-gender characters never share a voice. */
    fun voices(p: Project, multilingualOnly: Boolean = false): List<String> {
        val out = ArrayList<String>()
        for (i in (if (p.cast.isEmpty()) 0 until 2 else p.cast.indices)) {
            val pool = pool(p, i, multilingualOnly)
            out += pool.firstOrNull { it !in out } ?: pool.first()
        }
        return out
    }

    /**
     * How character [i] sounds, on top of their voice: pitch in Hz and speed in %. A kid voice made from an adult one
     * is lifted a lot; the second and third characters of the same kind are nudged apart so no two sound alike.
     */
    fun profile(p: Project, i: Int, voice: String): Pair<Int, Int> {
        val c = FunSkit.character(p, i)
        var pitch = 0; var rate = 0
        when (c.age) {
            "kid" -> if (voice == KID_GIRL) { pitch = 4; rate = 4 } else { pitch = if (c.female) 38 else 48; rate = 8 }
            "old" -> { pitch = if (voice == OLD_MAN) -4 else -14; rate = -10 }
        }
        // Same kind as an earlier character: a different colour of voice.
        val same = (0 until i).count { j -> FunSkit.character(p, j).let { it.female == c.female && it.age == c.age } }
        pitch += listOf(0, -10, 9)[same.coerceAtMost(2)]
        return pitch to rate
    }

    /** How a line is delivered: (pitch Hz, speed %) from the pose and sound of the line. */
    fun delivery(s: Scene): Pair<Int, Int> = when {
        s.type == "laugh" -> 6 to 6
        s.pose == "shock" -> 10 to 12
        s.pose == "angry" -> 4 to 10
        s.pose in setOf("sad", "cry") -> -8 to -12
        s.pose == "proud" -> -3 to -6
        s.pose in setOf("facepalm", "shrug") -> -2 to -4
        s.pose == "think" -> 0 to -4
        else -> 0 to 0
    }

    private fun pct(base: String) = Regex("([+-]?\\d+)%").find(base)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    private fun rate(base: String, extra: Int) = (pct(base) + extra).coerceIn(-40, 60).let { if (it >= 0) "+$it%" else "$it%" }
    private fun hz(v: Int) = if (v >= 0) "+${v}Hz" else "${v}Hz"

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
            val k = scene.speaker.coerceIn(0, cast.size - 1)
            val piece = File(dir, "line_$i.mp3")
            // The character's own voice first, then other voices of the same kind (never another character's voice
            // while one is left, so two characters never swap voices; never one voice for the whole skit).
            val others = cast.filterIndexed { j, _ -> j != k }
            val chain = (listOf(cast[k]) + pool(p, k, multilingualOnly).filter { it != cast[k] && it !in others } + pool(p, k, multilingualOnly).filter { it in others }).distinct()
            var r: VoiceResult? = null; var last = ""
            for (id in chain) {
                val (cp, cr) = profile(p, k, id); val (dp, dr) = delivery(scene)
                r = runCatching { EdgeTts.speak(text, id, rate(rate, cr + dr), piece, hz(cp + dp)) }
                    .onFailure { last = it.message?.take(60) ?: "" }.getOrNull()
                if (r != null) { if (id != cast[k]) log("Voice ${cast[k]} did not answer; line ${i + 1} uses $id."); break }
                if (cancelled()) throw IllegalStateException("Stopped")
            }
            if (r == null) throw NoNaturalVoice("No voice for ${FunSkit.character(p, k).name} could be reached right now ($last). The skit is never read by one voice, so it will be recorded again by itself in a few minutes.")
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
