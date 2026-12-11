package com.nmsd.clipforge

import com.nmsd.clipforge.ai.AnalysisClip
import com.nmsd.clipforge.ai.AnalysisResult
import com.nmsd.clipforge.ai.CaptionService
import com.nmsd.clipforge.ai.Http
import com.nmsd.clipforge.ai.ViralAnalyzer
import com.nmsd.clipforge.ai.cleanJson
import com.nmsd.clipforge.data.Languages
import com.nmsd.clipforge.data.ProjectSettings
import com.nmsd.clipforge.data.Word
import com.nmsd.clipforge.media.YouTubeDownloader
import com.nmsd.clipforge.youtube.YouTubeApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private val analyzer = ViralAnalyzer(com.nmsd.clipforge.ai.GeminiClient("k", "m"))
    private val s = ProjectSettings(clipCount = 3, minClipSec = 20, maxClipSec = 60)

    @Test fun postProcessClampsDedupesAndRanks() {
        val raw = listOf(
            AnalysisClip(10.0, 100.0, "too long", virality_score = 90),   // trimmed to 60s
            AnalysisClip(20.0, 50.0, "overlaps first", virality_score = 80), // overlaps -> dropped
            AnalysisClip(200.0, 205.0, "too short", virality_score = 70),  // extended to 20s
            AnalysisClip(590.0, 640.0, "past end", virality_score = 60),   // clamped to duration
            AnalysisClip(300.0, 330.0, "4th", virality_score = 50),        // over clipCount
        )
        val out = analyzer.postProcess(raw, 600.0, s)
        assertEquals(listOf("too long", "too short", "past end"), out.map { it.title })
        assertEquals(60.0, out[0].end_seconds - out[0].start_seconds, 1e-6)
        assertEquals(20.0, out[1].end_seconds - out[1].start_seconds, 1e-6)
        assertTrue(out[2].end_seconds <= 600.0)
        assertTrue(out[2].end_seconds - out[2].start_seconds >= 5)
    }

    @Test fun lineBuilderGroupsShortPunchyLines() {
        val words = "So the real secret nobody tells you is this. Compounding works.".split(" ")
            .mapIndexed { i, w -> Word(w, i * 0.3, i * 0.3 + 0.28) }
        val lines = CaptionService.buildLines(words, 3, "en")
        assertTrue(lines.all { it.words.size <= 3 })
        assertEquals(words.size, lines.sumOf { it.words.size })
        // sentence end splits the line
        assertTrue(lines.any { it.words.last().text == "this." })
        // lines are chronological and non-overlapping
        lines.zipWithNext().forEach { (a, b) -> assertTrue(a.end <= b.start + 1e-9) }
    }

    @Test fun lineBuilderHandlesArabicAndHindiPunctuation() {
        val ar = listOf("هذا", "سيغير", "كل", "شيء؟", "نعم")
            .mapIndexed { i, w -> Word(w, i * 0.4, i * 0.4 + 0.35) }
        val l = CaptionService.buildLines(ar, 5, "ar")
        assertEquals("شيء؟", l.first().words.last().text)
        val hi = listOf("यह", "सच", "है।", "चलो", "देखें")
            .mapIndexed { i, w -> Word(w, i * 0.4, i * 0.4 + 0.35) }
        assertEquals("है।", CaptionService.buildLines(hi, 5, "hi").first().words.last().text)
    }

    @Test fun parsesGeminiAnalysisJsonEvenWithFences() {
        val text = "```json\n{\"detected_language\":\"hi\",\"content_type\":\"podcast\",\"clips\":[{\"start_seconds\":12.5,\"end_seconds\":48,\"title\":\"राज़\",\"hook_text\":\"सबसे बड़ा राज़\",\"virality_score\":91,\"hashtags\":[\"shorts\"],\"extra\":1}]}\n```"
        val r = Http.json.decodeFromString<AnalysisResult>(cleanJson(text))
        assertEquals("hi", r.detected_language)
        assertEquals(91, r.clips.first().virality_score)
        val clips = analyzer.toClips(r)
        assertEquals("राज़", clips.first().title)
    }

    @Test fun youtubeUrlHandling() {
        assertTrue(YouTubeDownloader.isYouTubeUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertTrue(YouTubeDownloader.isYouTubeUrl("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertTrue(YouTubeDownloader.isYouTubeUrl("m.youtube.com/watch?v=dQw4w9WgXcQ&t=3"))
        assertFalse(YouTubeDownloader.isYouTubeUrl("https://vimeo.com/123"))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", YouTubeDownloader.canonicalUrl("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals("https://www.youtube.com/watch?v=dQw4w9WgXcQ", YouTubeDownloader.canonicalUrl("https://youtube.com/live/dQw4w9WgXcQ"))
    }

    @Test fun shortsTitle() {
        assertEquals("Big secret #Shorts", YouTubeApi.buildTitle("Big secret"))
        assertEquals("Already #shorts", YouTubeApi.buildTitle("Already #shorts"))
        assertEquals(100, YouTubeApi.buildTitle("x".repeat(120)).length)
    }

    @Test fun languages() {
        assertTrue(Languages.sameLanguage("en-US", "en"))
        assertFalse(Languages.sameLanguage("hi", "en"))
        assertEquals("Arabic", Languages.name("ar"))
        assertTrue(Languages.all.size >= 30)
    }
}
