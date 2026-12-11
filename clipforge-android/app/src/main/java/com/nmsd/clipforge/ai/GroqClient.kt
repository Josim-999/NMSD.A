package com.nmsd.clipforge.ai

import kotlinx.coroutines.delay
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File

/**
 * Optional: Groq's free Whisper endpoint (https://console.groq.com/keys) gives precise
 * word-level timestamps - the same Whisper model the Python clip generators use locally.
 */
class GroqClient(private val apiKey: String) {
    data class WhisperWord(val word: String, val start: Double, val end: Double)
    data class Transcript(val language: String?, val words: List<WhisperWord>)

    suspend fun transcribe(audio: File, languageHint: String?): Transcript {
        var attempt = 0
        while (true) {
            attempt++
            val form = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", audio.name, audio.asRequestBody("audio/mp4".toMediaType()))
                .addFormDataPart("model", "whisper-large-v3-turbo")
                .addFormDataPart("response_format", "verbose_json")
                .addFormDataPart("timestamp_granularities[]", "word")
                .addFormDataPart("timestamp_granularities[]", "segment")
                .apply { if (!languageHint.isNullOrBlank() && languageHint != "auto") addFormDataPart("language", languageHint) }
                .build()
            val req = Request.Builder().url("https://api.groq.com/openai/v1/audio/transcriptions")
                .header("Authorization", "Bearer $apiKey").post(form).build()
            val resp = Http.client.newCall(req).await()
            val text = resp.use { it.body?.string() ?: "" }
            if (resp.code == 429 && attempt < 5) { delay(8000L * attempt); continue }
            if (!resp.isSuccessful) throw ApiException(resp.code, "Groq ${resp.code}: ${text.take(300)}")
            val o = Http.json.parseToJsonElement(text).jsonObject
            val words = o["words"]?.jsonArray?.map {
                val w = it.jsonObject
                WhisperWord(w["word"]!!.jsonPrimitive.content.trim(), w["start"]!!.jsonPrimitive.double, w["end"]!!.jsonPrimitive.double)
            }?.filter { it.word.isNotBlank() } ?: emptyList()
            return Transcript(o["language"]?.jsonPrimitive?.contentOrNull?.let(::whisperLangToIso), words)
        }
    }

    private fun whisperLangToIso(name: String): String = when (name.lowercase()) {
        "english" -> "en"; "hindi" -> "hi"; "arabic" -> "ar"; "spanish" -> "es"; "portuguese" -> "pt"
        "french" -> "fr"; "german" -> "de"; "russian" -> "ru"; "japanese" -> "ja"; "korean" -> "ko"
        "chinese" -> "zh"; "indonesian" -> "id"; "turkish" -> "tr"; "urdu" -> "ur"; "bengali" -> "bn"
        "italian" -> "it"; "vietnamese" -> "vi"; "thai" -> "th"; "tamil" -> "ta"; "telugu" -> "te"
        "marathi" -> "mr"; "gujarati" -> "gu"; "punjabi" -> "pa"; "persian" -> "fa"; "polish" -> "pl"
        "dutch" -> "nl"; "ukrainian" -> "uk"; "malay" -> "ms"; "tagalog" -> "fil"; "swahili" -> "sw"; "hebrew" -> "he"
        else -> if (name.length <= 3) name.lowercase() else name
    }
}
