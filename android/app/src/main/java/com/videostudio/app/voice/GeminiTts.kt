package com.videostudio.app.voice

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * Expressive narration from Gemini's text-to-speech (free quota on the user's Gemini key):
 * varied pace and emphasis instead of a flat read. Gemini returns raw audio without word timings,
 * so timings for the captions are estimated from where the speech and the pauses are.
 */
object GeminiTts {
    /**
     * Natural human narrators (3.21), chosen from Gemini's voice library for conversational storytelling; the
     * earlier eight stay selectable. Voice id -> what it sounds like (from the library's own descriptions).
     */
    val NATURAL: List<Pair<String, String>> = listOf(
        "Puck" to "Puck: upbeat podcaster (M)",
        "Achird" to "Achird: friendly, warm, casual (M)",
        "en-us-brio" to "Brio: journalist, intimate talk-show (M)",
        "Sadachbia" to "Sadachbia: lively daily-digest host (M)",
        "Umbriel" to "Umbriel: laid-back explainer (M)",
        "Zubenelgenubi" to "Zubenelgenubi: casual, conversational (M)",
        "en-us-storyteller-13" to "Storyteller 13: intimate storyteller (M)",
        "en-us-podcaster-5" to "Podcaster 5: enthusiastic radio host (M)",
        "en-us-mako" to "Mako: energetic video host (M)",
        "Charon" to "Charon: steady documentary explainer (M)",
        "Enceladus" to "Enceladus: soft, breathy storyteller (M)",
        "Aoede" to "Aoede: breezy, relaxed host (F)",
        "Callirrhoe" to "Callirrhoe: easy-going, casual (F)",
        "en-us-veda" to "Veda: approachable radio host (F)",
        "en-us-kira" to "Kira: cool, confident video host (F)",
        "en-us-podcaster-2" to "Podcaster 2: NPR-style interviewer (F)",
        "Despina" to "Despina: smooth, polished (F)",
        "Kore" to "Kore: firm, news anchor (F)",
        "Fenrir" to "Fenrir: excitable, high energy (M)",
        "Leda" to "Leda: youthful, vibrant (F)",
        "Orus" to "Orus: firm (M)",
        "Zephyr" to "Zephyr: bright (F)",
    )
    val VOICES: List<String> = NATURAL.map { it.first }
    fun label(id: String) = NATURAL.firstOrNull { it.first == id }?.second ?: id
    /** Newest first; all tested live on the owner's key (3.21). */
    val MODELS = listOf("gemini-3.8-flash-tts", "gemini-3.1-flash-tts-preview", "gemini-2.5-flash-preview-tts", "gemini-2.5-pro-preview-tts")
    /** How the narrator should sound: a real person, never an announcer or an assistant. */
    const val STYLE = "A warm, natural human storyteller talking to one friend: relaxed and conversational, real emphasis on the key words, " +
        "varied pace, short natural pauses between sentences, genuine curiosity. Not an announcer, not robotic."
    /** 3.58: the same person speaking Bangla. */
    const val STYLE_BANGLA = "A young Bangladeshi creator from Dhaka telling one friend something surprising, in natural spoken Bangla with a standard " +
        "Bangladeshi accent (never an Indian or foreign accent): relaxed and conversational, real emphasis on the key words, questions that rise, varied pace, " +
        "short natural pauses and breaths. Not a newsreader, not an announcer, not robotic."

    /**
     * The request for one model. Gemini 3.x voices take the style as speechMetadata on the text (measured: an
     * instruction inside the text makes 3.8 talk 3x longer, and developer instructions are refused), so the text
     * stays word for word; 2.5 voices read a style line before the text, as before.
     */
    fun body(model: String, text: String, voiceName: String): JSONObject {
        val style = if (com.videostudio.app.ai.Bangla.has(text)) STYLE_BANGLA else STYLE
        val part = if (model.startsWith("gemini-3")) JSONObject().put("text", text).put("speechMetadata", JSONObject().put("style", style))
            else JSONObject().put("text", "$style Read the text exactly, word for word:\n\n$text")
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(part))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName)))))
    }

    /** Raw 16-bit PCM and its sample rate from Gemini's audio: a WAV file (3.8) or bare L16 with the rate in the type. */
    fun pcmOf(data: ByteArray, mime: String): Pair<ByteArray, Int> {
        if (data.size > 44 && String(data, 0, 4, Charsets.US_ASCII) == "RIFF" && String(data, 8, 4, Charsets.US_ASCII) == "WAVE") {
            var rate = 24000; var i = 12
            while (i + 8 <= data.size) {
                val id = String(data, i, 4, Charsets.US_ASCII)
                val len = (data[i + 4].toInt() and 0xFF) or ((data[i + 5].toInt() and 0xFF) shl 8) or ((data[i + 6].toInt() and 0xFF) shl 16) or ((data[i + 7].toInt() and 0xFF) shl 24)
                if (id == "fmt ") rate = (data[i + 12].toInt() and 0xFF) or ((data[i + 13].toInt() and 0xFF) shl 8) or ((data[i + 14].toInt() and 0xFF) shl 16)
                if (id == "data") { val end = if (len <= 0 || i + 8 + len > data.size) data.size else i + 8 + len; return data.copyOfRange(i + 8, end) to rate }
                i += 8 + len + (len and 1)
            }
            return data.copyOfRange(44, data.size) to rate
        }
        return data to (Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000)
    }
    var base = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent"

    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(3, TimeUnit.MINUTES).build()

    fun speak(apiKey: String, text: String, voiceName: String, out: File): VoiceResult {
        if (apiKey.isBlank()) throw VoiceError("no Gemini key")
        var last = ""
        for (model in MODELS) {
            val (code, resp) = runCatching {
                http.newCall(Request.Builder().url(base.format(model)).header("x-goog-api-key", apiKey)
                    .post(body(model, text, voiceName).toString().toRequestBody("application/json".toMediaType())).build()).execute()
                    .use { it.code to (it.body?.string() ?: "") }
            }.getOrElse { throw VoiceError("could not reach Gemini: ${it.message}") }
            if (code != 200) { last = "$model answered $code"; continue }
            val part = runCatching {
                JSONObject(resp).getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts").getJSONObject(0).getJSONObject("inlineData")
            }.getOrNull() ?: run { last = "$model returned no audio"; null } ?: continue
            val (pcm, rate) = pcmOf(android.util.Base64.decode(part.getString("data"), android.util.Base64.DEFAULT), part.optString("mimeType"))
            writeWav(out, pcm, rate)
            val samples = ShortArray(pcm.size / 2) { i -> ((pcm[2 * i].toInt() and 0xFF) or (pcm[2 * i + 1].toInt() shl 8)).toShort() }
            val seconds = samples.size.toDouble() / rate
            return VoiceResult(out, estimateWords(text, samples, rate), seconds, "Gemini · ${label(voiceName).substringBefore(":")}")
        }
        throw VoiceError("Gemini voice unavailable ($last)")
    }

    private fun writeWav(f: File, pcm: ByteArray, rate: Int) {
        RandomAccessFile(f, "rw").use { r ->
            r.setLength(0)
            fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())
            fun le16(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte())
            r.write("RIFF".toByteArray()); r.write(le32(36 + pcm.size)); r.write("WAVE".toByteArray())
            r.write("fmt ".toByteArray()); r.write(le32(16)); r.write(le16(1)); r.write(le16(1)); r.write(le32(rate)); r.write(le32(rate * 2)); r.write(le16(2)); r.write(le16(16))
            r.write("data".toByteArray()); r.write(le32(pcm.size)); r.write(pcm)
        }
    }

    /**
     * Word timings from the audio: 10 ms frames are marked as speech or silence, the silences are
     * removed, and each word gets a share of the remaining speech time in proportion to its length
     * (punctuation adds a pause). Accurate to about a word, which is what captions need.
     */
    fun estimateWords(text: String, samples: ShortArray, rate: Int): List<Word> {
        val tokens = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty() || samples.isEmpty()) return emptyList()
        val frame = maxOf(1, rate / 100)
        val n = samples.size / frame
        val energy = DoubleArray(n) { i -> var s = 0.0; for (j in i * frame until (i + 1) * frame) s += abs(samples[j].toInt()).toDouble(); s / frame }
        val peak = energy.maxOrNull() ?: 0.0
        val speech = BooleanArray(n) { energy[it] > peak * 0.04 }
        val speechTimes = (0 until n).filter { speech[it] }.map { it * 0.01 }
        if (speechTimes.isEmpty()) return emptyList()
        val weights = tokens.map { t -> t.length.toDouble() + if (t.last() in ".!?।") 6.0 else if (t.last() in ",;:—") 3.0 else 1.0 }
        val total = weights.sum()
        var acc = 0.0
        return tokens.mapIndexed { i, t ->
            val a = speechTimes[((acc / total) * (speechTimes.size - 1)).toInt().coerceIn(0, speechTimes.size - 1)]
            acc += weights[i]
            val b = speechTimes[((acc / total) * (speechTimes.size - 1)).toInt().coerceIn(0, speechTimes.size - 1)]
            Word(t.trim('"'), a, maxOf(a + 0.08, b - 0.02))
        }
    }
}
