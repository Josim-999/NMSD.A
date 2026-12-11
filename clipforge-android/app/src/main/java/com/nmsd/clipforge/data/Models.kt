package com.nmsd.clipforge.data

import kotlinx.serialization.Serializable

@Serializable
enum class ProjectStatus { QUEUED, FETCHING, ANALYZING, DOWNLOADING, RENDERING, DONE, FAILED }

@Serializable
data class ProjectSettings(
    val clipCount: Int = 12,
    val minClipSec: Int = 20,
    val maxClipSec: Int = 60,
    val captionLanguage: String = "auto",
    val captionStyle: String = "bold_pop",
    val aspect: String = "9:16",
    val captionsEnabled: Boolean = true,
    val hookTitle: Boolean = true,
    val progressBar: Boolean = true,
    val emojis: Boolean = true,
    val zoomPunch: Boolean = true,
    val smartReframe: Boolean = true,
    val endCta: Boolean = true,
    val ctaText: String = "Follow for more",
    val watermark: String = "",
    val captionPosition: Float = 0.70f,
    val customInstructions: String = "",
)

@Serializable
data class Word(
    val text: String,
    val start: Double,
    val end: Double,
    val emphasis: Boolean = false,
)

@Serializable
data class CaptionLine(val words: List<Word>) {
    val start: Double get() = words.firstOrNull()?.start ?: 0.0
    val end: Double get() = words.lastOrNull()?.end ?: 0.0
}

@Serializable
data class EmojiMoment(val time: Double, val emoji: String)

@Serializable
data class UploadState(
    val status: String = "idle", // idle, queued, uploading, done, failed
    val progress: Float = 0f,
    val videoId: String? = null,
    val error: String? = null,
)

@Serializable
data class Clip(
    val id: String,
    val index: Int,
    val start: Double,
    val end: Double,
    val title: String,
    val hook: String,
    val description: String,
    val hashtags: List<String> = emptyList(),
    val score: Int = 0,
    val reason: String = "",
    val type: String = "",
    val captions: List<CaptionLine> = emptyList(),
    val emojiMoments: List<EmojiMoment> = emptyList(),
    val captionLanguage: String? = null,
    val captionsReady: Boolean = false,
    val outputPath: String? = null,
    val renderStatus: String = "pending", // pending, rendering, done, failed
    val renderError: String? = null,
    val styleOverride: String? = null,
    val upload: UploadState = UploadState(),
) {
    val duration: Double get() = end - start
}

@Serializable
data class Project(
    val id: String,
    val createdAt: Long,
    val sourceType: String, // "youtube" | "file"
    val sourceUrl: String? = null,
    val sourceUri: String? = null,
    val title: String = "New project",
    val thumbnailUrl: String? = null,
    val durationSec: Double = 0.0,
    val settings: ProjectSettings = ProjectSettings(),
    val status: ProjectStatus = ProjectStatus.QUEUED,
    val progress: Float = 0f,
    val statusText: String = "Queued",
    val error: String? = null,
    val detectedLanguage: String? = null,
    val contentType: String? = null,
    val summary: String? = null,
    val localVideoPath: String? = null,
    val clips: List<Clip> = emptyList(),
)

data class Language(val code: String, val name: String, val native: String)

object Languages {
    val all = listOf(
        Language("auto", "Same as video", "Auto"),
        Language("en", "English", "English"),
        Language("hi", "Hindi", "हिन्दी"),
        Language("ar", "Arabic", "العربية"),
        Language("es", "Spanish", "Español"),
        Language("pt", "Portuguese", "Português"),
        Language("fr", "French", "Français"),
        Language("de", "German", "Deutsch"),
        Language("ru", "Russian", "Русский"),
        Language("ja", "Japanese", "日本語"),
        Language("ko", "Korean", "한국어"),
        Language("zh", "Chinese (Simplified)", "中文"),
        Language("id", "Indonesian", "Bahasa Indonesia"),
        Language("tr", "Turkish", "Türkçe"),
        Language("ur", "Urdu", "اردو"),
        Language("bn", "Bengali", "বাংলা"),
        Language("it", "Italian", "Italiano"),
        Language("vi", "Vietnamese", "Tiếng Việt"),
        Language("th", "Thai", "ไทย"),
        Language("ta", "Tamil", "தமிழ்"),
        Language("te", "Telugu", "తెలుగు"),
        Language("mr", "Marathi", "मराठी"),
        Language("gu", "Gujarati", "ગુજરાતી"),
        Language("pa", "Punjabi", "ਪੰਜਾਬੀ"),
        Language("fa", "Persian", "فارسی"),
        Language("pl", "Polish", "Polski"),
        Language("nl", "Dutch", "Nederlands"),
        Language("uk", "Ukrainian", "Українська"),
        Language("ms", "Malay", "Bahasa Melayu"),
        Language("fil", "Filipino", "Filipino"),
        Language("sw", "Swahili", "Kiswahili"),
        Language("he", "Hebrew", "עברית"),
    )

    fun name(code: String?): String = all.firstOrNull { it.code == code }?.name ?: (code ?: "Unknown")

    /** Scripts written without spaces between words. */
    fun isUnspaced(code: String?): Boolean = code in setOf("zh", "ja", "th")

    fun sameLanguage(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return a.substringBefore('-').lowercase() == b.substringBefore('-').lowercase()
    }
}
