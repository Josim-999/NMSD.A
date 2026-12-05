package com.videostudio.app.ai

import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import com.videostudio.app.data.objects
import com.videostudio.app.data.strings
import org.json.JSONObject

/**
 * 3.31 (Fun Video Studio): a funny animated skit from a topic alone, in the style of the owner's reference reels
 * (Laugh & Repeat, 80K followers, top reels 150K-600K plays). What those reels do, measured from their best ones:
 * - 12-31 s, one joke: a confrontation or question in the first 2 s, a quick setup, ONE twist line at ~60-75 %,
 *   then a laughing payoff (they cut to a laughing reaction) that makes people replay and tag friends.
 * - Two or three cartoon characters (round white heads, bold outlines, flat coloured clothes) in one everyday place
 *   (school, store, doctor, court, home, plane, classroom); each character has its own voice; no narrator.
 * - A white rounded header banner on top with a teaser and two laughing emoji ("The definition of real love 😂😂").
 * - Word-by-word captions in the lower middle; a "Moments later..." time card between setup and twist.
 * - Caption: setup + tease of the twist (never the answer) + 😂, then #ComedySketch #AnimatedComedy #FunnyReels
 *   #PlotTwist and the country tags #USA #UK #Canada #Australia.
 * Fun Video Studio adds what the owner asked for on top: 3D characters below, 15-20 matching pictures above, and the
 * skit dubbed into other languages. Their reels use a celebrity reaction clip and a TV time card; the app makes its own
 * laughing payoff and time card instead (never someone else's footage).
 */
object FunSkit {
    /** Poses the 3D characters can act. */
    val POSES = listOf("talk", "shock", "laugh", "angry", "sad", "proud", "point", "dance", "think", "facepalm", "shrug", "cry")
    /** Places the built-in cartoon set can draw (anything else falls back to a plain room). */
    val SETTINGS = listOf("classroom", "school", "store", "office", "home", "street", "doctor", "court", "plane", "park", "restaurant", "gym", "car", "party", "bedroom", "kitchen", "police", "hospital")
    /** Shirt colours used when the writer gives none (the reels' flat, bright clothes). */
    val SHIRTS = listOf("#2F80ED", "#F2C94C", "#EB5757", "#27AE60", "#9B51E0", "#F2994A", "#56CCF2", "#E84393")

    /** Spoken words per second of a skit (characters talk a little faster than a narrator). */
    const val WORDS_PER_SECOND = 2.8
    const val MIN_WORDS = 70   // about 25 s
    const val MAX_WORDS = 110  // about 39 s

    fun prompt(p: Project, feedback: String = ""): String = """
You write viral animated comedy skits for Instagram Reels, Facebook Reels, TikTok and YouTube Shorts.
Write ONE short, genuinely funny skit about: "${p.topic.trim()}".
${if (p.audience.isNotBlank()) "Audience: ${p.audience.trim()}.\n" else ""}${if (feedback.isNotBlank()) "Fix this in the new version: ${feedback.trim()}\n" else ""}
THE FORMAT THAT WORKS (copy it exactly):
- 2 or 3 characters in ONE everyday place (classroom, store, doctor, court, office, home, plane, street, restaurant...).
  Every line is spoken by a character, in their own voice. No narrator.
- Line 1 (first 2 seconds): a confrontation, a strange request or a question that makes people stop scrolling.
- Lines 2-5: a quick setup. Use the rule of three or a misunderstanding that builds.
- The TWIST: one short, unexpected line at about 60-75 % of the skit that flips the meaning of everything before it
  (a double meaning, a literal answer, a role reversal, a confession). Deadpan. Under 12 words.
- One reaction line after the twist (shock, a comeback, or someone realising).
- The LAST scene is "laugh": a character bursts out laughing ("Ha ha ha!" or a short laughing comeback).
- ${MIN_WORDS}-${MAX_WORDS} spoken words in total (25-39 seconds), 9 to 14 lines, each line at most 14 words.
- Clean, family-friendly and advertiser-friendly: no swearing, no sexual jokes, no insults about race, religion,
  gender, disability or nationality, no real people's names. Funny for anyone in any country (it will be translated).
- Original: a fresh joke that fits the topic, not a famous joke copied word for word.

FOR THE VIDEO (every line):
- "speaker": index of the character who says it (0, 1 or 2).
- "pose": how the speaker acts it, one of: ${POSES.joinToString()}.
- "setting": where it happens, one of: ${SETTINGS.joinToString()} (usually the same for the whole skit).
- "query": 2-4 concrete English words for a real PHOTO that shows what this line is about (e.g. "school building
  fire", "alarm clock bed", "doctor stethoscope"). Things a camera can photograph, never feelings or abstract words.
  A different query for every line: the video shows 15-20 different pictures.
- "wiki": exact English Wikipedia title if the line names a real place, object or thing with an article, else "".
- "emphasis": the one funniest word of the line (it gets a zoom punch).
- "cut": true only on the first line after a time jump ("Moments later..." card), else false. At most once.

Answer only JSON:
{
 "title": "the skit in 3-6 words",
 "header": "white banner text on top: a teaser of 3-7 words + 2 laughing emoji, e.g. \"The definition of real love 😂😂\"",
 "cast": [{"name": "first name", "gender": "male|female", "age": "kid|adult|old", "shirt": "#RRGGBB"}],
 "scenes": [
  {"say": "exact spoken words", "type": "skit", "speaker": 0, "pose": "talk", "setting": "classroom", "query": "...", "wiki": "", "emphasis": "...", "cut": false},
  {"say": "Ha ha ha!", "type": "laugh", "speaker": 1, "pose": "laugh", "setting": "classroom", "query": "...", "emphasis": "ha", "cut": false}
 ],
 "comment_question": "a question that makes viewers tag a friend or answer in the comments",
 "mood": "playful",
 "publish": {
  "titles": ["3 titles of 3-6 words with 😂"],
  "teaser": "Instagram/Facebook caption: the setup in one sentence, then a tease of the twist WITHOUT giving it away, + one emoji",
  "description": "2 short sentences for YouTube",
  "hashtags": ["ComedySketch", "AnimatedComedy", "FunnyReels", "PlotTwist", "a topic tag", "USA", "UK", "Canada", "Australia"]
 }
}
""".trim()

    /** Words spoken in a skit. */
    fun words(scenes: List<Scene>) = scenes.sumOf { s -> s.say.split(Regex("\\s+")).count { it.isNotBlank() } }

    /**
     * Applies the writer's answer to [p]. Repairs what a weak model gets wrong instead of failing: speakers in range,
     * known poses, a laugh ending, one time card at most, a query on every line. Throws only when it is not a skit.
     */
    fun apply(p: Project, o: JSONObject) {
        val cast = objects(o.optJSONArray("cast")).mapIndexedNotNull { i, c ->
            val name = c.optString("name").trim().take(16).ifBlank { return@mapIndexedNotNull null }
            val gender = c.optString("gender").lowercase().let { if (it.startsWith("f")) "female" else "male" }
            val age = c.optString("age").lowercase().let { if (it in setOf("kid", "old")) it else "adult" }
            val shirt = c.optString("shirt").trim().takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) } ?: SHIRTS[i % SHIRTS.size]
            "$name|$gender|$age|$shirt"
        }.take(3).ifEmpty { listOf("Sam|male|adult|${SHIRTS[0]}", "Mia|female|adult|${SHIRTS[1]}") }
        val scenes = objects(o.optJSONArray("scenes")).map { Scene.fromJson(it) }.filter { it.say.isNotBlank() }.toMutableList()
        if (scenes.size < 4) throw IllegalStateException("The skit came back with only ${scenes.size} lines. Try again.")
        val setting = scenes.map { it.setting }.firstOrNull { it in SETTINGS } ?: "home"
        var cutSeen = false
        for ((i, s) in scenes.withIndex()) {
            s.type = if (s.type == "laugh") "laugh" else "skit"
            if (s.speaker !in cast.indices) s.speaker = i % cast.size
            if (s.pose !in POSES) s.pose = if (s.type == "laugh") "laugh" else "talk"
            if (s.setting !in SETTINGS) s.setting = setting
            if (s.cut && (cutSeen || i == 0)) s.cut = false
            if (s.cut) cutSeen = true
            if (s.query.isBlank()) s.query = (s.setting + " " + p.topic.split(Regex("\\s+")).take(2).joinToString(" ")).trim()
            if (s.text.isBlank()) s.text = s.emphasis
            if (s.type == "laugh") s.emoji = "😂"
        }
        // Every skit ends on a laugh (the payoff that makes people replay and share).
        if (scenes.last().type != "laugh") {
            val laugher = (scenes.last().speaker + 1) % cast.size
            scenes += Scene(say = "Ha ha ha!", type = "laugh", speaker = laugher, pose = "laugh", setting = setting,
                query = scenes.last().query, emphasis = "ha", emoji = "😂")
        }
        p.format = "fun"
        p.cast = cast
        p.scenes = scenes
        p.title = o.optString("title").trim().ifBlank { p.topic }.take(80)
        p.header = o.optString("header").trim().take(60).ifBlank { p.title.take(40) + " 😂😂" }
        p.commentQuestion = o.optString("comment_question").trim()
        p.mood = "playful"
        val publish = o.optJSONObject("publish")
        p.titleOptions = strings(publish?.optJSONArray("titles")).map { it.take(90) }
        p.ytTitle = p.titleOptions.firstOrNull() ?: p.title
        p.teaser = publish?.optString("teaser")?.trim()?.take(220) ?: ""
        p.description = publish?.optString("description")?.trim() ?: ""
        p.hashtags = strings(publish?.optJSONArray("hashtags")).map { it.removePrefix("#").replace(" ", "") }.distinct().take(12)
            .ifEmpty { listOf("ComedySketch", "AnimatedComedy", "FunnyReels", "PlotTwist", "USA", "UK", "Canada", "Australia") }
        o.optJSONObject("compliance")?.let { if (it.optBoolean("made_for_kids", false)) p.madeForKids = true }
    }

    /** Problems worth one rewrite (never blocks: the first skit is kept when the rewrite is not better). */
    fun issues(p: Project): List<String> {
        val out = ArrayList<String>()
        val w = words(p.scenes)
        if (w < MIN_WORDS - 15) out += "The skit is too short ($w words); make it $MIN_WORDS-$MAX_WORDS words."
        if (w > MAX_WORDS + 25) out += "The skit is too long ($w words); cut it to $MIN_WORDS-$MAX_WORDS words."
        if (p.scenes.count { it.type == "skit" } < 6) out += "Use at least 8 lines so the setup builds before the twist."
        if (p.scenes.map { it.query.lowercase() }.distinct().size < p.scenes.size * 2 / 3) out += "Give every line its own photo query."
        if (p.scenes.any { it.say.split(Regex("\\s+")).size > 18 }) out += "Keep every line at most 14 words."
        return out
    }

    /** A character of [Project.cast]. */
    data class Character(val name: String, val female: Boolean, val age: String, val shirt: Int)

    fun character(p: Project, i: Int): Character {
        val parts = p.cast.getOrNull(i)?.split('|') ?: emptyList()
        val shirt = runCatching { android.graphics.Color.parseColor(parts.getOrNull(3) ?: SHIRTS[i % SHIRTS.size]) }.getOrDefault(0xFF2F80ED.toInt())
        return Character(parts.getOrNull(0) ?: "Sam", parts.getOrNull(1) == "female", parts.getOrNull(2) ?: "adult", shirt)
    }
}
