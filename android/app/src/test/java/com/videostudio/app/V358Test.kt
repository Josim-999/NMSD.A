package com.videostudio.app

import com.videostudio.app.ai.Bangla
import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.ai.ContentGate
import com.videostudio.app.ai.JudgeMode
import com.videostudio.app.ai.MediaFinder
import com.videostudio.app.ai.Prompts
import com.videostudio.app.ai.ScriptCheck
import com.videostudio.app.ai.Translate
import com.videostudio.app.cloud.FreeCloud
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import com.videostudio.app.data.Source
import com.videostudio.app.render.Scene3D
import com.videostudio.app.render.SkillFx
import com.videostudio.app.render.Timeline
import com.videostudio.app.voice.BanglaVoice
import com.videostudio.app.voice.VoiceResult
import com.videostudio.app.voice.Voices
import com.videostudio.app.voice.Word
import com.videostudio.app.work.Pipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 3.58: videos in Bangla: the script rules, numbers, voice takes, captions, pictures and posts. */
class V358Test {
    private fun p(topic: String, vararg s: Scene) = Project(id = "x", topic = topic, language = "Bangla").also { it.scenes = s.toMutableList(); it.writer = "Pollinations" }

    private fun battery() = p("why phone batteries die in the cold",
        Scene("শীতে আপনার ফোন কেন হঠাৎ বন্ধ হয়ে যায়?", type = "hook", text = "শীতে ফোন বন্ধ কেন?", query = "phone battery cold"),
        Scene("মাইনাস ২০ ডিগ্রিতে ব্যাটারির শক্তি কমে যায় প্রায় ৫০ শতাংশ।", type = "stat", value = "50%", label = "শক্তি কমে", query = "phone battery"),
        Scene("ব্যাটারির ভেতরে লিথিয়াম আয়ন তখন খুব ধীরে চলে।", text = "আয়ন ধীরে চলে", query = "battery ions"),
        Scene("কিন্তু আসল চমকটা এখানেই।", text = "আসল চমক", query = "phone battery"),
        Scene("এটা কি ব্যাটারির দোষ, নাকি ফোনের?", type = "question", text = "এটা কি ব্যাটারির দোষ, নাকি ফোনের?", items = listOf("ব্যাটারির দোষ", "ফোনের"), query = "phone"),
        Scene("গরম পকেটে রাখলেই আপনার ফোন আবার জেগে ওঠে।", text = "পকেটে রাখুন", query = "phone pocket"),
        Scene("তাই শীতে ফোন বন্ধ হলে আপনি ভয় পাবেন না।", type = "outro", text = "আপনার রায় কী?", items = listOf("হ্যাঁ", "না"), query = "phone"))

    @Test fun onlyTheLanguageOfThePromptChanges() {
        val en = Project(id = "a", topic = "octopus hearts"); val bn = Project(id = "a", topic = "octopus hearts", language = "Bangla")
        for (lite in listOf(false, true)) {
            fun make(p: Project) = if (lite) Prompts.scriptLite(p, "", "", "") else Prompts.script(p, "", "", "")
            val e = make(en); val b = make(bn)
            assertTrue(e.contains("English") && !Bangla.has(e))
            assertTrue(b.contains(Bangla.PROMPT))
            val r = Prompts.wordRange(60, "Bangla"); val w = Prompts.wordRange(60)
            // The words per second and the counts that follow from it are the only other difference.
            fun same(s: String) = s.replace("${r.first}", "${w.first}").replace("${r.last}", "${w.last}").replace(Regex("in about [0-9]+ to [0-9]+ scenes"), "").replace("2.5 words a second", "2.7 words a second")
            assertEquals("lite=$lite", same(e), same(b.replace(Bangla.PROMPT, "English")))
        }
        val long = Prompts.scriptLite(bn.also { it.researchNotes = "fact ".repeat(9000) }, "", "", "")
        assertTrue("${long.length}", long.length <= Prompts.LITE_MAX_CHARS)
    }

    @Test fun digitsAndUnits() {
        assertEquals("১২,০০,০০০ টাকা", Bangla.digits("1,200,000 টাকা"))
        assertEquals("GPT-4 আর 5G, iPhone 16", Bangla.digits("GPT-4 আর 5G, iPhone 16"))
        assertEquals("৭০%", Bangla.digits("70%"))
        assertEquals("৳৩.৫ কোটি", Bangla.money(3.5e7, "৳"))
        assertEquals(7_000_000.0, Bangla.amount(" ৭০ লাখ")!!, 0.1)
        assertEquals(45.0, Bangla.amount("45%")!!, 0.0)
        assertTrue(Bangla.forMatching("৭০ লাখ মানুষ ১২ মাস").startsWith("7000000 মানুষ 12 months"))
        assertEquals("আসল সত্য", Bangla.label("Fact"))
        assertEquals("কম অক্সিজেনের রক্ত", Bangla.label("OXYGEN-POOR BLOOD"))
    }

    @Test fun convertedNumbersAreCheckedNotRefused() {
        fun bad(say: String, ev: String) = Bangla.unsourced(listOf(Scene(say)), ev)
        assertEquals(emptyList<String>(), bad("৭০ লাখ মানুষ এটা ব্যবহার করে।", "used by 7 million people"))
        assertEquals(emptyList<String>(), bad("২০০ কোটি মানুষ।", "2 billion users"))
        assertEquals("ten times too much is caught", 1, bad("৭ কোটি মানুষ এটা ব্যবহার করে।", "used by 7 million people").size)
        assertEquals(emptyList<String>(), bad("১৯৬৯ সালে ৫০ শতাংশ।", "In 1969, 50% of them"))
        assertEquals(listOf("83 শতাংশ"), bad("৮৩ শতাংশ মানুষ।", "nothing"))
    }

    @Test fun aGoodBanglaScriptPassesTheGate() {
        val p = battery(); p.researchNotes = "At -20 degrees a phone battery loses 50% of its power"; p.sources = listOf(Source("cold", "https://example.com"))
        Bangla.prepare(p); ContentGate.tidy(p)
        assertEquals(emptyList<String>(), ContentGate.check(p))
        val r = ScriptCheck.check(p.scenes, 60, research = p.researchNotes, sources = listOf("x https://example.com"), language = "Bangla")
        assertTrue(r.toString(), r.issues.none { "not in Bangla" in it || "hook" in it || "bookish" in it })
        p.scenes[2].say = "The ions move slowly in the cold."
        assertTrue(ContentGate.check(p).any { "not in Bangla" in it })
        assertTrue("an English script never wins a Bangla race",
            ScriptCheck.check(p.scenes.map { Scene("Your phone dies in the cold.") }, 60, language = "Bangla").score < 40)
    }

    @Test fun fullStopsAndCuts() {
        val p = p("চাঁদ", Scene("চাঁদ প্রতি বছর দূরে সরে যাচ্ছে", text = "চাঁদ দূরে যাচ্ছে"))
        ContentGate.tidy(p)
        assertEquals("চাঁদ প্রতি বছর দূরে সরে যাচ্ছে।", Bangla.nfc(p.scenes[0].say))
        assertEquals("a letter never loses its vowel sign", "ব্যাটারির", Bangla.cut("ব্যাটারির", 4))
    }

    @Test fun theViewerJudgesInBangla() {
        assertEquals("ব্যাটারির দোষ" to "ফোনের", JudgeMode.answers("এটা কি ব্যাটারির দোষ, নাকি ফোনের?"))
        assertEquals("হ্যাঁ" to "না", JudgeMode.answers("আপনি কি এটা করবেন?"))
        assertEquals("Yes" to "No", JudgeMode.answers("Would you do it?"))
    }

    @Test fun picturesLogosAnd3dFollowBanglaWords() {
        assertTrue(Bangla.hints("ব্যাটারির চার্জ শেষ").containsAll(listOf("battery", "charging")))
        assertFalse("a thing is not a gene", "genes" in Bangla.hints("এই জিনিসটা দেখুন"))
        val s = listOf(Scene("ফেসবুকের নতুন নিয়ম।"), Scene("চ্যাটজিপিটি এখন ছবি আঁকে।"))
        BrandSpotter.mark(s, "facebook ai")
        assertEquals("Facebook", s[0].brand); assertEquals("ChatGPT", s[1].brand)
        assertTrue(Bangla.names("ফেসবুকের", "Facebook"))
        assertEquals("the same 3D for the same subject", Scene3D.planShots(listOf(Scene("Your heart pumps blood."))) { false }[0], Scene3D.planShots(listOf(Scene("আপনার হৃৎপিণ্ড রক্ত পাম্প করে।"))) { false }[0])
        assertEquals(SkillFx.burstFor("money"), SkillFx.burstFor("টাকার"))
        assertTrue(MediaFinder.key("ব্যাটারি।") == Bangla.nfc("ব্যাটারি"))
        assertEquals("abc1", MediaFinder.key("Abc-1!"))
        assertEquals(Bangla.nfc("চাঁদ"), ContentGate.topicWords("চাঁদের রহস্য").single())
    }

    @Test fun captionsFollowTheVoice() {
        val scenes = listOf(Scene(Bangla.nfc("বাড়ি হয়ে গেল।")), Scene(Bangla.nfc("তারপর কী হলো?")))
        // The voice answers in the other spelling of ড় and য়.
        val words = listOf("বা\u09DCি", "হ\u09DFে", "গেল", "তারপর", "কী", "হলো").mapIndexed { i, w -> Word(w, i * 0.4, i * 0.4 + 0.3) }
        val t = Timeline(scenes, words, 2.6)
        assertEquals(listOf(0, 0, 0, 1, 1, 1), t.words.map { it.scene })
        assertEquals("a caption never runs past the full stop", "গেল।", t.captions.first { g -> g.words.any { it.text == "গেল।" } }.words.last().text)
    }

    @Test fun everySentenceIsItsOwnTake() {
        val text = "শীতে আপনার ফোন কেন বন্ধ হয়? ব্যাটারির ভেতরে আয়ন ধীরে চলে। কিন্তু আসল চমকটা এখানেই। পকেটে রাখলেই ফোন জেগে ওঠে।"
        val takes = BanglaVoice.plan(text)
        assertEquals(4, takes.size); assertEquals(text, takes.joinToString(" ") { it.text })
        assertTrue("small moves only", takes.all { it.rate in -5..6 && it.pitch in -4..8 })
        val out = File.createTempFile("bangla", ".mp3")
        val pitches = java.util.Collections.synchronizedSet(HashSet<String>())
        val r = BanglaVoice.speak(text, "bn-BD-PradeepNeural", "+0%", out) { t, v, _, pitch, f ->
            pitches += pitch; f.writeBytes(ByteArray(144 * 100)) // 2.4 s
            VoiceResult(f, t.split(" ").mapIndexed { i, w -> Word(w, 0.1 + i * 0.1, 0.18 + i * 0.1) }, 2.4, v)
        }
        assertEquals(0L, out.length() % 144)
        assertEquals("the sound is as long as its word times say", out.length() / 144 * 0.024, r.seconds, 0.001)
        assertEquals(text.split(" "), r.words.map { it.text })
        assertTrue(r.words.zipWithNext().all { (a, b) -> b.start >= a.start })
        assertTrue(pitches.size >= 3)
        // One take fails: the whole script in one go, as before.
        var whole = 0
        BanglaVoice.speak(text, "v", "+0%", out) { t, v, _, _, f -> if (t != text) throw IllegalStateException("closed"); whole++; VoiceResult(f, listOf(Word("x", 0.0, 1.0)), 9.0, v) }
        assertEquals(1, whole)
        out.delete()
    }

    @Test fun voices() {
        assertEquals("bn-BD-PradeepNeural", Voices.forLanguage("Bangla").first().id)
        assertEquals("an English voice never reads a Bangla script", "bn-BD-PradeepNeural", Voices.forVideo("en-US-AndrewNeural", "Bangla"))
        assertEquals("en-US-BrianMultilingualNeural", Voices.forVideo("en-US-BrianMultilingualNeural", "Bangla"))
        assertEquals("en-US-AndrewNeural", Voices.forVideo("en-US-AndrewNeural", "English"))
        assertEquals(listOf("bn-BD-PradeepNeural", "en-US-BrianMultilingualNeural"), Voices.natural("bn-BD-PradeepNeural"))
    }

    @Test fun postsAndLanguages() {
        assertEquals(listOf("hi", "en", "es", "fr", "pt"), Translate.five("Bangla"))
        assertEquals(Translate.FIVE, Translate.five("English"))
        assertFalse("bn" in Translate.forVideo("Bangla", Translate.DEFAULT))
        assertEquals(Translate.DEFAULT, Translate.forVideo("English", Translate.DEFAULT))
        assertTrue(Translate.dubVoices("en", female = false).first().startsWith("en-US-"))
        assertTrue(FreeCloud.speaksBangla("versionName = \"3.58\"")); assertTrue(FreeCloud.speaksBangla("versionName = \"4.0\""))
        assertFalse(FreeCloud.speaksBangla("versionName = \"3.54\""))
    }
}
