package com.nmsd.clipforge.ai

import com.nmsd.clipforge.data.Clip
import com.nmsd.clipforge.data.Languages
import com.nmsd.clipforge.data.ProjectSettings
import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min

@Serializable
data class AnalysisClip(
    val start_seconds: Double = 0.0,
    val end_seconds: Double = 0.0,
    val title: String = "",
    val hook_text: String = "",
    val description: String = "",
    val hashtags: List<String> = emptyList(),
    val virality_score: Int = 0,
    val virality_reason: String = "",
    val clip_type: String = "",
    val opening_line: String = "",
)

@Serializable
data class AnalysisResult(
    val detected_language: String = "",
    val content_type: String = "",
    val video_summary: String = "",
    val clips: List<AnalysisClip> = emptyList(),
)

/** Finds viral moments with Gemini. Handles long videos by analysing overlapping windows and merging. */
class ViralAnalyzer(private val gemini: GeminiClient) {

    private val schema = Schema.obj(
        listOf("detected_language", "content_type", "clips"),
        "detected_language" to Schema.str("ISO 639-1 code of the main spoken language"),
        "content_type" to Schema.str("podcast, interview, tutorial, lecture, commentary, vlog, gaming, sports, music, other"),
        "video_summary" to Schema.str("One sentence summary of the video"),
        "clips" to Schema.arr(
            Schema.obj(
                listOf("start_seconds", "end_seconds", "title", "hook_text", "virality_score"),
                "start_seconds" to Schema.num(),
                "end_seconds" to Schema.num(),
                "title" to Schema.str(),
                "hook_text" to Schema.str(),
                "description" to Schema.str(),
                "hashtags" to Schema.arr(Schema.str()),
                "virality_score" to Schema.int(),
                "virality_reason" to Schema.str(),
                "clip_type" to Schema.str(),
                "opening_line" to Schema.str(),
            )
        ),
    )

    companion object {
        /** Low media resolution keeps ~100 tokens/sec, so ~2.5h fits in the 1M context. Window anyway for safety. */
        const val WINDOW_SEC = 3600.0
        const val OVERLAP_SEC = 60.0
    }

    suspend fun analyze(
        fileUri: String, mime: String?, durationSec: Double, settings: ProjectSettings,
        onProgress: (String) -> Unit,
    ): AnalysisResult {
        val metaLanguage = if (settings.captionLanguage == "auto") "the same language as spoken in the video"
        else Languages.name(settings.captionLanguage)

        val windows = mutableListOf<Pair<Double, Double>?>()
        if (durationSec <= WINDOW_SEC + 300 || durationSec <= 0) windows += null
        else {
            var s = 0.0
            while (s < durationSec) {
                windows += s to min(durationSec, s + WINDOW_SEC)
                s += WINDOW_SEC - OVERLAP_SEC
            }
        }
        val perWindow = if (windows.size == 1) settings.clipCount
        else max(4, (settings.clipCount * 1.5 / windows.size).toInt() + 1)

        val all = mutableListOf<AnalysisClip>()
        var lang = ""; var type = ""; var summary = ""
        windows.forEachIndexed { i, w ->
            onProgress(if (windows.size > 1) "AI watching part ${i + 1}/${windows.size}…" else "AI is watching the whole video…")
            val prompt = Prompts.analysisUser(
                perWindow, settings.minClipSec, settings.maxClipSec, metaLanguage,
                durationSec, w?.first, w?.second, settings.customInstructions,
            )
            val text = gemini.generate(
                parts = listOf(GeminiClient.fileUriPart(fileUri, mime, w?.first, w?.second), GeminiClient.textPart(prompt)),
                system = Prompts.analysisSystem(),
                schema = schema,
                lowMediaResolution = true,
                temperature = 0.4,
            )
            val r = Http.json.decodeFromString<AnalysisResult>(cleanJson(text))
            if (lang.isBlank()) lang = r.detected_language
            if (type.isBlank()) type = r.content_type
            if (summary.isBlank()) summary = r.video_summary
            all += r.clips
        }
        return AnalysisResult(lang, type, summary, postProcess(all, durationSec, settings))
    }

    /** Validation + overlap suppression (ported from the Python generators' dedupe step). */
    fun postProcess(raw: List<AnalysisClip>, durationSec: Double, s: ProjectSettings): List<AnalysisClip> {
        val dur = if (durationSec > 0) durationSec else Double.MAX_VALUE
        val fixed = raw.mapNotNull { c ->
            var start = c.start_seconds.coerceAtLeast(0.0)
            var end = c.end_seconds.coerceAtMost(dur)
            if (end <= start) return@mapNotNull null
            if (end - start > s.maxClipSec) end = start + s.maxClipSec
            if (end - start < s.minClipSec) {
                // Extend short picks forward (or backward at the end of the video) to the minimum length.
                end = min(dur, start + s.minClipSec)
                if (end - start < s.minClipSec) start = max(0.0, end - s.minClipSec)
            }
            if (end - start < 5) null else c.copy(start_seconds = start, end_seconds = end)
        }.sortedByDescending { it.virality_score }

        val kept = mutableListOf<AnalysisClip>()
        for (c in fixed) {
            val clash = kept.any { k ->
                val ov = min(k.end_seconds, c.end_seconds) - max(k.start_seconds, c.start_seconds)
                ov > 0.35 * min(k.end_seconds - k.start_seconds, c.end_seconds - c.start_seconds)
            }
            if (!clash) kept += c
            if (kept.size >= s.clipCount) break
        }
        return kept
    }

    fun toClips(result: AnalysisResult): List<Clip> = result.clips.mapIndexed { i, c ->
        Clip(
            id = "c${i + 1}_${(c.start_seconds * 10).toLong()}",
            index = i + 1,
            start = c.start_seconds, end = c.end_seconds,
            title = c.title.ifBlank { "Clip ${i + 1}" }.take(100),
            hook = c.hook_text,
            description = c.description,
            hashtags = c.hashtags.map { it.removePrefix("#").replace(" ", "") }.filter { it.isNotBlank() }.distinct(),
            score = c.virality_score.coerceIn(0, 100),
            reason = c.virality_reason,
            type = c.clip_type,
        )
    }
}
