package com.videostudio.app

import com.videostudio.app.ai.FunSkit
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import com.videostudio.app.voice.CastVoices
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 3.35 (owner: "only one side is speaking; copy the reels exactly; match the voice with the character"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V335DialogueVoicesTest {
    @Test
    fun aSkitIsAlwaysAConversation() {
        val prompt = FunSkit.prompt(Project(id = "d1", topic = "smoking in a store", format = "fun", language = "English"))
        assertTrue(prompt.contains("CONVERSATION") && prompt.contains("Speakers ALTERNATE") && prompt.contains("15-28 seconds"))
        // A writer that sends one character and one speaker: a second character is added and they take turns.
        val solo = """{"title":"x","cast":[{"name":"Bob","gender":"male","age":"adult"}],"scenes":[
            {"say":"Excuse me, you cannot smoke in here.","speaker":0},{"say":"But I bought these cigarettes here!","speaker":0},
            {"say":"We also sell toilet paper, sir.","speaker":0},{"say":"Doesn't mean you use it here.","speaker":0}]}"""
        val p = Project(id = "d2", topic = "x", format = "fun")
        FunSkit.apply(p, JSONObject(solo))
        assertEquals(2, p.cast.size)
        assertTrue(FunSkit.character(p, 1).female)
        assertEquals(listOf(0, 1, 0, 1), p.scenes.filter { it.type != "laugh" }.map { it.speaker })
        assertEquals(2, CastVoices.voices(p).distinct().size)
        // A monologue is sent back for a rewrite.
        val q = Project(id = "d3", topic = "x", format = "fun", cast = listOf("A|male|adult|#2F80ED", "B|female|adult|#F2C94C"),
            scenes = (0 until 6).map { Scene(say = "line $it", type = "skit", speaker = if (it < 5) 0 else 1) }.toMutableList())
        assertTrue(FunSkit.dialogue(q).size == 2)
        q.scenes.forEachIndexed { i, s -> s.speaker = i % 2 }
        assertTrue(FunSkit.dialogue(q).isEmpty())
    }

    @Test
    fun voicesFitTheCharacters() {
        val p = Project(id = "v1", topic = "x", format = "fun",
            cast = listOf("Teacher|male|adult|#2F80ED", "Tim|male|kid|#F2C94C", "Grandpa|male|old|#EB5757", "Boss|male|adult|#27AE60"))
        val v = CastVoices.voices(p)
        val prof = p.cast.indices.map { CastVoices.profile(p, it, v[it]) }
        assertTrue("kid higher and faster", prof[1].first > 30 && prof[1].second > 0)
        assertTrue("old lower and slower", prof[2].first < 0 && prof[2].second < 0)
        assertTrue("two adult men never sound alike", prof[0] != prof[3] || v[0] != v[3])
        assertEquals(4, v.distinct().size)
        // Lines are acted: a shock is faster and higher than a sad line.
        val shock = CastVoices.delivery(Scene(say = "What?!", pose = "shock")); val sad = CastVoices.delivery(Scene(say = "oh", pose = "sad"))
        assertTrue(shock.first > sad.first && shock.second > sad.second)
    }

    @Test
    fun neverOneVoiceForTheWholeSkit() {
        val pipe = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(!pipe.contains("using one voice"))
        val cast = File("src/main/java/com/videostudio/app/voice/CastVoices.kt").readText()
        assertTrue(cast.contains("throw NoNaturalVoice") && cast.contains("hz(cp + dp)"))
    }
}
