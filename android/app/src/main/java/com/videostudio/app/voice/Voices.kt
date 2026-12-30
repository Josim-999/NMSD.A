package com.videostudio.app.voice

import java.io.File
import java.util.Locale

class VoiceError(message: String) : Exception(message)

/** No natural human voice could be reached (3.21): the video is recorded again by itself later, never with a robotic voice. */
class NoNaturalVoice(message: String) : Exception(message)

data class Word(val text: String, val start: Double, val end: Double)

data class VoiceResult(val audio: File, val words: List<Word>, val seconds: Double, val voice: String)

data class VoiceOption(val id: String, val label: String, val language: String, val locale: Locale)

object Voices {
    val all = listOf(
        VoiceOption("en-US-AndrewNeural", "Andrew — US male, warm", "English", Locale.US),
        VoiceOption("en-US-BrianNeural", "Brian — US male, casual", "English", Locale.US),
        VoiceOption("en-US-AvaNeural", "Ava — US female, friendly", "English", Locale.US),
        VoiceOption("en-US-EmmaNeural", "Emma — US female, cheerful", "English", Locale.US),
        VoiceOption("en-US-ChristopherNeural", "Christopher — US male, deep", "English", Locale.US),
        VoiceOption("en-GB-RyanNeural", "Ryan — UK male", "English", Locale.UK),
        VoiceOption("en-GB-SoniaNeural", "Sonia — UK female", "English", Locale.UK),
        VoiceOption("en-IN-PrabhatNeural", "Prabhat — India male", "English", Locale("en", "IN")),
        VoiceOption("en-IN-NeerjaNeural", "Neerja — India female", "English", Locale("en", "IN")),
        VoiceOption("bn-BD-PradeepNeural", "Pradeep — Dhaka male", "Bangla", Locale("bn", "BD")),
        VoiceOption("bn-BD-NabanitaNeural", "Nabanita — Dhaka female", "Bangla", Locale("bn", "BD")),
        // 3.58: Microsoft's most human international voices also speak Bangla; the owner picks by ear.
        VoiceOption("en-US-BrianMultilingualNeural", "Brian — international male, casual", "Bangla", Locale("bn", "BD")),
        VoiceOption("en-US-EmmaMultilingualNeural", "Emma — international female", "Bangla", Locale("bn", "BD")),
        VoiceOption("bn-IN-BashkarNeural", "Bashkar — Kolkata male", "Bangla", Locale("bn", "IN")),
        VoiceOption("bn-IN-TanishaaNeural", "Tanishaa — Kolkata female", "Bangla", Locale("bn", "IN")),
        VoiceOption("hi-IN-MadhurNeural", "Madhur — Hindi male", "Hindi", Locale("hi", "IN")),
        VoiceOption("hi-IN-SwaraNeural", "Swara — Hindi female", "Hindi", Locale("hi", "IN")),
        VoiceOption("ur-PK-AsadNeural", "Asad — Urdu male", "Urdu", Locale("ur", "PK")),
        VoiceOption("ar-SA-HamedNeural", "Hamed — Arabic male", "Arabic", Locale("ar", "SA")),
        VoiceOption("es-ES-AlvaroNeural", "Alvaro — Spanish male", "Spanish", Locale("es", "ES")),
        VoiceOption("fr-FR-HenriNeural", "Henri — French male", "French", Locale.FRANCE),
        VoiceOption("de-DE-ConradNeural", "Conrad — German male", "German", Locale.GERMANY),
        VoiceOption("pt-BR-AntonioNeural", "Antonio — Portuguese (BR) male", "Portuguese", Locale("pt", "BR")),
        VoiceOption("id-ID-ArdiNeural", "Ardi — Indonesian male", "Indonesian", Locale("id", "ID")),
    )

    val languages: List<String> = all.map { it.language }.distinct()

    /**
     * Microsoft's most human-sounding versions of a voice (3.21): the "Multilingual" neural voices have natural
     * breathing and intonation; tried first, then the voice as chosen.
     */
    fun natural(id: String): List<String> {
        val ml = mapOf("en-US-AndrewNeural" to "en-US-AndrewMultilingualNeural", "en-US-BrianNeural" to "en-US-BrianMultilingualNeural",
            "en-US-AvaNeural" to "en-US-AvaMultilingualNeural", "en-US-EmmaNeural" to "en-US-EmmaMultilingualNeural")
        // 3.58: when one Dhaka voice cannot be reached, a voice of the same gender that also speaks Bangla.
        val spare = mapOf("bn-BD-PradeepNeural" to "en-US-BrianMultilingualNeural", "bn-BD-NabanitaNeural" to "en-US-EmmaMultilingualNeural")
        return listOfNotNull(ml[id], id, spare[id])
    }

    /** 3.58: the voice for a video: the chosen one when it speaks the video's language, else that language's first voice. */
    fun forVideo(id: String, language: String): String =
        if (language != "Bangla" || find(id).let { it.id == id && it.language == language }) id else forLanguage(language).first().id

    fun find(id: String): VoiceOption = all.firstOrNull { it.id == id } ?: all.first()

    fun forLanguage(language: String): List<VoiceOption> = all.filter { it.language == language }.ifEmpty { all }

    /** "+8%" -> 1.08, for the phone's own voice. */
    fun rateFactor(rate: String): Float =
        ((rate.trim().removeSuffix("%").toFloatOrNull() ?: 0f) / 100f + 1f).coerceIn(0.5f, 2f)
}
