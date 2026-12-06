package com.videostudio.app.work

import com.videostudio.app.ai.Translate
import com.videostudio.app.data.Project
import com.videostudio.app.render.AudioMix
import com.videostudio.app.render.VideoRenderer
import com.videostudio.app.voice.CastVoices
import com.videostudio.app.voice.EdgeTts
import com.videostudio.app.voice.Speech
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * 3.31 (owner: "multi-language, so anyone can select the language, like on the Facebook page"): the video's voices
 * dubbed into every language in Settings → Languages, after the video is made (never during the script).
 *
 * - The lines are translated once (the same cached translation the YouTube titles and subtitles use, no extra AI call).
 * - Each translated line is spoken by its character's own multilingual Microsoft voice (same characters, new language)
 *   and placed at the time the original line starts, sped up a little when a language needs more words.
 * - Music and sound effects are the SAME as the original (the music is generated from the video's seed).
 * - Results, in the project's "languages" folder:
 *   video_all_languages.mp4  the video with one audio track per language that viewers can switch between;
 *   dub_<code>.wav           each language's full soundtrack, for YouTube Studio (Languages → Add → Audio) and
 *                            Facebook's audio tracks (Meta Business Suite → the video → Audio tracks);
 *   subs_<code>.srt          subtitles in that language.
 */
class Dub(private val log: (String) -> Unit, private val cancelled: () -> Boolean) {
    data class Result(val folder: File, val languages: List<String>, val multiTrack: File?)

    fun make(p: Project, dir: File, video: File, versions: Map<String, Translate.Version>, rate: String, music: Boolean, sfx: Boolean): Result {
        val out = File(dir, "languages").apply { mkdirs() }
        val spans = runCatching { Translate.readSpans(File(dir, "spans.json").readText()) }.getOrDefault(emptyList())
        if (spans.size != p.scenes.size) throw IllegalStateException("the scene times are missing; make the video again")
        val duration = p.durationSec.takeIf { it > 1 } ?: (spans.last().second + 0.6)
        val usable = versions.filter { it.value.lines.size == p.scenes.size }
        if (usable.isEmpty()) throw IllegalStateException("no translation with every line came back")
        val voices = CastVoices.voices(p, multilingualOnly = true)
        val renderer = VideoRenderer(1080, 1920)
        val tracks = java.util.Collections.synchronizedList(ArrayList<Pair<String, ShortArray>>())
        // Three languages at a time: about a minute for eight languages.
        val pool = Executors.newFixedThreadPool(3)
        for ((code, v) in usable) pool.submit {
            if (cancelled()) return@submit
            runCatching {
                val voice = ShortArray((duration * RATE).toInt() + RATE)
                for ((i, scene) in p.scenes.withIndex()) {
                    val text = Speech.forVoice(v.lines[i].trim()); if (text.isBlank()) continue
                    val id = voices.getOrElse(scene.speaker.coerceAtLeast(0)) { voices.first() }
                    val start = spans[i].first
                    val room = (spans.getOrNull(i + 1)?.first ?: duration) - start
                    val piece = File(out, "tmp_${code}_$i.mp3")
                    // 3.35: the same character profile (kids higher, older people lower) and line delivery as the original.
                    val k = scene.speaker.coerceIn(0, voices.size - 1)
                    val (cp, cr) = CastVoices.profile(p, k, id); val (dp, dr) = CastVoices.delivery(scene)
                    val pitch = (cp + dp).let { if (it >= 0) "+${it}Hz" else "${it}Hz" }
                    var r = EdgeTts.speak(text, id, rate, piece, pitch)
                    // A longer language gets a slightly faster read so it stays with the pictures (at most +35 %).
                    if (r.seconds > room * 1.08) {
                        val faster = "+" + ((r.seconds / room - 1) * 100).toInt().coerceIn(8, 35) + "%"
                        r = runCatching { EdgeTts.speak(text, id, faster, piece, pitch) }.getOrDefault(r)
                    }
                    val (pcm, srcRate, ch) = renderer.decodeAudio(piece)
                    place(voice, mono24k(pcm, srcRate, ch), (start * RATE).toInt())
                    piece.delete()
                }
                // The same comedy sounds at the same moments as the original.
                val snd = com.videostudio.app.render.Toon2D.sounds(p.scenes, spans)
                val plan = AudioMix.Plan(durationSec = duration, sceneStarts = snd.whooshes, music = music, sfx = sfx,
                    seed = p.id.hashCode(), mood = p.mood, pops = snd.pops, hits = snd.hits,
                    boings = snd.boings, scratches = snd.scratches, wahs = snd.wahs, laughs = snd.laughs,
                    fx = snd.fx, silences = snd.silences)
                val mixed = AudioMix.mix(voice, RATE, 1, plan)
                writeWav(File(out, "dub_$code.wav"), mixed, AudioMix.RATE)
                File(out, "subs_$code.srt").writeText(Translate.srt(v.lines, spans))
                tracks += code to mixed
                log("Dubbed: ${Translate.LANGUAGES[code] ?: code}.")
            }.onFailure { log("Could not dub ${Translate.LANGUAGES[code] ?: code} (${it.message?.take(60)}).") }
        }
        pool.shutdown()
        pool.awaitTermination(15, TimeUnit.MINUTES)
        File(out, "subs_en.srt").writeText(Translate.srt(p.scenes.map { it.say }, spans))
        val ordered = usable.keys.mapNotNull { k -> synchronized(tracks) { tracks.firstOrNull { it.first == k } } }
        var multi: File? = null
        if (ordered.isNotEmpty() && !cancelled()) {
            val f = File(out, "video_all_languages.mp4")
            runCatching { renderer.addAudioTracks(video, ordered, f); multi = f }
                .onFailure { f.delete(); log("The all-languages video could not be built (${it.message?.take(60)}); the language soundtracks are ready.") }
        }
        return Result(out, ordered.map { it.first }, multi)
    }

    companion object {
        /** Edge voices are 24 kHz mono; the dub is built at that rate, AudioMix brings it to 48 kHz. */
        const val RATE = 24_000

        /** Files of a project's dubbed languages, if made. */
        fun folder(dir: File) = File(dir, "languages")

        /** Adds [src] into [dst] from [at] (overlapping lines add up, clipped). */
        fun place(dst: ShortArray, src: ShortArray, at: Int) {
            for (k in src.indices) {
                val j = at + k
                if (j !in dst.indices) break
                dst[j] = (dst[j] + src[k]).coerceIn(-32768, 32767).toShort()
            }
        }

        /** Mixes down to mono and resamples to 24 kHz (linear: speech only). */
        fun mono24k(pcm: ShortArray, rate: Int, channels: Int): ShortArray {
            val ch = channels.coerceAtLeast(1)
            val frames = pcm.size / ch
            val mono = FloatArray(frames) { f -> var sum = 0f; for (c in 0 until ch) sum += pcm[f * ch + c]; sum / ch }
            if (rate == RATE) return ShortArray(frames) { mono[it].toInt().toShort() }
            val n = (frames.toLong() * RATE / rate).toInt()
            return ShortArray(n) { i ->
                val x = i.toDouble() * rate / RATE
                val a = x.toInt().coerceIn(0, frames - 1); val b = (a + 1).coerceAtMost(frames - 1)
                val t = (x - a).toFloat()
                (mono[a] * (1 - t) + mono[b] * t).toInt().coerceIn(-32768, 32767).toShort()
            }
        }

        /** 16-bit mono WAV. */
        fun writeWav(f: File, data: ShortArray, rate: Int) {
            RandomAccessFile(f, "rw").use { o ->
                o.setLength(0)
                fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
                fun le16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
                val bytes = data.size * 2
                o.write("RIFF".toByteArray()); o.write(le32(36 + bytes)); o.write("WAVEfmt ".toByteArray())
                o.write(le32(16)); o.write(le16(1)); o.write(le16(1)); o.write(le32(rate)); o.write(le32(rate * 2)); o.write(le16(2)); o.write(le16(16))
                o.write("data".toByteArray()); o.write(le32(bytes))
                val b = ByteArray(bytes)
                for (i in data.indices) { b[2 * i] = data[i].toByte(); b[2 * i + 1] = (data[i].toInt() shr 8).toByte() }
                o.write(b)
            }
        }
    }
}
