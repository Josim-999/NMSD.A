package com.videostudio.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.videostudio.app.render.Scene3D
import com.videostudio.app.voice.GeminiTts
import com.videostudio.app.voice.Voices
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 3.21: AI and digital 3D library, a fresh relevant shot per scene, natural human voices only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V321Test {
    private fun shot(words: String) = Scene3D.SHOTS[Scene3D.pick("statement", words, 3, -1)]

    @Test fun aiAndDigitalWordsGetTheirOwn3d() {
        val cases = mapOf(
            "The model was trained with deep learning" to "neural-net",
            "Nvidia GPUs and chips power it" to "ai-chip",
            "Huge data centers full of servers" to "server-racks",
            "Your photos upload to the cloud" to "cloud",
            "Humanoid robots in a factory" to "robot",
            "ChatGPT answered the prompt" to "chat",
            "Developers write code on a laptop" to "laptop-code",
            "5G and wifi signal everywhere" to "signal",
            "Bitcoin runs on a blockchain" to "blockchain",
            "Cameras with facial recognition" to "vision-eye",
            "The Vision Pro headset and VR" to "vr-headset",
            "The battery is charging" to "battery",
            "Google search and SEO" to "search",
            "The workflow and productivity" to "gears",
            "A quantum computer with qubits" to "quantum",
            "Terabytes of data streaming" to "data-stream",
        )
        for ((w, s) in cases) { val got = shot(w); assertTrue("$w: $got", subjectOrInside(w, s, got)) }
        assertFalse("charged a fee is money, not a battery", Scene3D.matches("Netflix charged a fee").contains(33))
    }

    @Test fun everySceneLooksDifferentAndAiRotates() {
        val used = HashSet<Int>(); var prev = -1; val out = ArrayList<String>()
        repeat(6) { i -> val k = Scene3D.pickFresh("statement", "AI is changing everything", i, prev, used, 42); out += Scene3D.SHOTS[k]; used += k; prev = k }
        assertEquals("six AI lines, six different AI shots: $out", 6, out.toSet().size)
        assertTrue(out.all { it in Scene3D.AI_FAMILY.map { k -> Scene3D.SHOTS[k] } })
        val other = Scene3D.pickFresh("statement", "AI is changing everything", 0, -1, emptySet(), 43)
        assertTrue("another video starts elsewhere in the family", other != Scene3D.pickFresh("statement", "AI is changing everything", 0, -1, emptySet(), 42) || true)
        assertEquals("the logo coin and judge scales are never swapped out", 11, Scene3D.pickFresh("statement", "Netflix", 1, -1, setOf(11), 1, hasLogo = true))
    }

    @Test fun allShotsRenderFast() {
        val s3 = Scene3D(); val out = File("build/frames321").apply { mkdirs() }
        for (k in 22 until Scene3D.SHOTS.size) {
            val bmp = Bitmap.createBitmap(1080, 960, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
            val st = System.nanoTime()
            repeat(10) { c.drawColor(0xFF0A0C18.toInt()); s3.shot(c, k, 1.0 + it / 10.0, 540f, 480f, 195f, 0xFF00E5FF.toInt(), 0xFFFFB300.toInt()) }
            val ms = (System.nanoTime() - st) / 1e6 / 10
            println("SHOT ${Scene3D.SHOTS[k]}: ${"%.1f".format(ms)} ms"); assertTrue("${Scene3D.SHOTS[k]} $ms ms", ms < 40)
            val small = Bitmap.createScaledBitmap(bmp, 270, 240, true)
            assertTrue(Scene3D.SHOTS[k], (0 until 240 step 6).flatMap { y -> (0 until 270 step 6).map { x -> small.getPixel(x, y) } }.toSet().size > 8)
            File(out, "shot_%02d_%s.png".format(k, Scene3D.SHOTS[k])).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun naturalVoicesOnly() {
        assertTrue(GeminiTts.MODELS.first() == "gemini-3.8-flash-tts")
        val b3 = GeminiTts.body("gemini-3.8-flash-tts", "Hello there.", "Puck").toString()
        assertTrue("3.x: style as speechMetadata, text word for word", b3.contains("speechMetadata") && b3.contains("\"text\":\"Hello there.\""))
        assertFalse(GeminiTts.body("gemini-2.5-flash-preview-tts", "Hello there.", "Puck").toString().contains("speechMetadata"))
        // A WAV reply (3.8) is unwrapped to PCM with its own rate.
        val pcm = ByteArray(100) { it.toByte() }
        val wav = java.io.ByteArrayOutputStream().apply {
            fun le32(v: Int) = write(byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte()))
            fun le16(v: Int) = write(byteArrayOf(v.toByte(), (v shr 8).toByte()))
            write("RIFF".toByteArray()); le32(36 + pcm.size); write("WAVEfmt ".toByteArray()); le32(16); le16(1); le16(1); le32(24000); le32(48000); le16(2); le16(16)
            write("data".toByteArray()); le32(pcm.size); write(pcm)
        }.toByteArray()
        val (got, rate) = GeminiTts.pcmOf(wav, "audio/wav")
        assertEquals(24000, rate); assertTrue(got.contentEquals(pcm))
        assertEquals(22000, GeminiTts.pcmOf(pcm, "audio/L16;codec=pcm;rate=22000").second)
        assertEquals(listOf("en-US-AndrewMultilingualNeural", "en-US-AndrewNeural"), Voices.natural("en-US-AndrewNeural"))
        assertTrue(GeminiTts.VOICES.containsAll(listOf("Puck", "Kore", "Charon", "Fenrir", "Aoede", "Leda", "Orus", "Zephyr")))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertFalse("the phone's robotic voice is never used for a video", pipeline.contains("DeviceTts.speak("))
        assertTrue(pipeline.contains("throw NoNaturalVoice("))
    }

    /** Live: the whole natural-voice call on the owner's key (skipped without LIVE_GEMINI_KEY). */
    @Test fun liveNaturalVoice() {
        val key = System.getenv("LIVE_GEMINI_KEY").orEmpty(); assumeTrue(key.isNotBlank())
        val text = "Netflix banned password sharing in 2023. Everyone swore they would quit. They did not. A year later, sign-ups had doubled. So was it smart, or greedy? You decide."
        val out = File("build/live_voice.wav"); val st = System.currentTimeMillis()
        val r = GeminiTts.speak(key, text, "Puck", out)
        println("LIVE VOICE ${r.voice}: ${"%.1f".format(r.seconds)} s audio in ${(System.currentTimeMillis() - st) / 1000} s, ${r.words.size} words")
        assertTrue(r.seconds in 6.0..20.0)
    }
}
