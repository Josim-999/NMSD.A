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
 * 3.32 (owner): the video is the cartoon itself, full screen, in 2D like the reels (render/Toon2D): no picture half and
 * no 3D half. The skit can be dubbed into other languages. Their reels use a celebrity reaction clip and a TV time card; the app makes its own
 * laughing payoff and time card instead (never someone else's footage).
 */
object FunSkit {
    /** Poses the 3D characters can act. */
    val POSES = listOf("talk", "shock", "laugh", "angry", "sad", "proud", "point", "dance", "think", "facepalm", "shrug", "cry")
    /** Places the built-in cartoon set can draw (anything else falls back to a plain room). */
    val SETTINGS = listOf("classroom", "school", "store", "office", "home", "street", "doctor", "court", "plane", "park", "restaurant", "gym", "car", "party", "bedroom", "kitchen", "police", "hospital", "jail", "wedding")
    /** Shirt colours used when the writer gives none (the reels' flat, bright clothes). */
    val SHIRTS = listOf("#2F80ED", "#F2C94C", "#EB5757", "#27AE60", "#9B51E0", "#F2994A", "#56CCF2", "#E84393")

    /** Spoken words per second of a skit (characters talk a little faster than a narrator). */
    const val WORDS_PER_SECOND = 2.8
    const val MIN_WORDS = 40   // about 15 s (3.35: as short and tight as the reference reels)
    const val MAX_WORDS = 80   // about 28 s

    fun prompt(p: Project, feedback: String = ""): String = """
You write viral animated comedy skits for Instagram Reels, Facebook Reels, TikTok and YouTube Shorts.
Write ONE short, genuinely funny skit about: "${p.topic.trim()}".
${if (p.audience.isNotBlank()) "Audience: ${p.audience.trim()}.\n" else ""}${if (feedback.isNotBlank()) "Fix this in the new version: ${feedback.trim()}\n" else ""}
THE FORMAT (copied from the owner's reference reels, Laugh & Repeat: 8-30 s, 150K-600K plays each):
- It is a CONVERSATION. 2 or 3 characters in ONE everyday place (store, classroom, doctor, office, home, court,
  restaurant, plane, street...) talk to EACH OTHER, fast, like real people, with zero filler. No narrator. No monologue.
- Speakers ALTERNATE: never more than 2 lines in a row by the same character. EVERY character speaks at least 2 lines.
  With 3 characters, all three speak.
- Line 1 (first 2 seconds) is a confrontation, a complaint or a strange question between them that stops the scroll,
  e.g. a cashier: "Excuse me sir, you cannot smoke in here." / a teacher: "Why are you sad? The school burned down!"
- 2-4 quick exchanges: the other character argues back with what sounds like perfect logic.
- The PUNCHLINE (the TWIST) is a sharp comeback or a dark-but-harmless honest answer that wins the argument and flips the meaning,
  e.g. "But I bought these cigarettes here!" -> "We also sell toilet paper, sir. Doesn't mean you use it here."
  e.g. "Why are you sad? School is gone!" -> "...Because you survived, teacher." It is the line people quote.
  Deadpan, under 12 words, punch word LAST. Give it "sfx": "gasp" (the audience gasps) unless another sound fits better.
- Then at most one reaction line, and the LAST scene is "laugh": someone bursts out laughing ("Ha ha ha!").
- ${MIN_WORDS}-${MAX_WORDS} spoken words in total (15-28 seconds), 6 to 10 lines, each line at most 14 words.
- Voices are matched to the characters: pick names, gender and age (kid, adult, old) that fit the roles
  (a student is a kid, a grandpa is old, a teacher or a boss is an adult).
- Clean, family-friendly and advertiser-friendly: no swearing, no sexual jokes, no insults about race, religion,
  gender, disability or nationality, no real people's names.
- Original: a fresh joke that fits the topic, not a famous joke copied word for word.
${ComedyBook.CRAFT}

THIS SKIT'S FORMAT (use it): ${ComedyBook.format(p).rule}
${if (p.isDesi) DESI else ComedyBook.langOf(p).let { if (it.code == "en") ENGLISH else ComedyBook.languageBlock(it) }}

FOR THE VIDEO (every line):
- "speaker": index of the character who says it (0, 1 or 2).
- "pose": how the speaker acts it, one of: ${POSES.joinToString()}.
- "setting": where it happens, one of: ${SETTINGS.joinToString()} (usually the same for the whole skit).
- Pick poses that ACT the line (the cartoon shows them): "shock" for a surprise, "facepalm" for a silly answer,
  "proud" for a smug line, "think" for a question, "angry" for a comeback, "point" when blaming someone.
- "emphasis": the one funniest word of the line (it gets a zoom punch).
- "cut": true only on the first line after a time jump ("Moments later..." card), else false. At most once.
${ComedyBook.SFX_RULES}

Answer only JSON:
{
 "title": "the skit in 3-6 words",
 "header": "white banner text on top: a teaser of 3-7 words + 2 laughing emoji, e.g. \"The definition of real love 😂😂\"",
 "cast": [{"name": "first name", "gender": "male|female", "age": "kid|adult|old", "shirt": "#RRGGBB"}],
 "scenes": [
  {"say": "exact spoken words", "type": "skit", "speaker": 0, "pose": "talk", "setting": "classroom", "emphasis": "...", "cut": false, "sfx": ""},
  {"say": "Ha ha ha!", "type": "laugh", "speaker": 1, "pose": "laugh", "setting": "classroom", "emphasis": "ha", "cut": false, "sfx": "laugh"}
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

    /**
     * 3.33, from the owner's reference pages (read from their public page data: titles, captions, lengths, plays):
     * Stickman Laughs (39K followers, English): 20-40 s stick-figure skits, recurring places (a prison series), friends,
     * a sad or strange situation with a funny reason; titles are curiosity questions or teasers with an emoji.
     */
    private val ENGLISH = """
THE STYLE (the owner's reference pages Laugh & Repeat and Stickman Laughs):
- Funny for anyone in any country (it will be translated).
- Simple, everyday situations with a strange or sad-looking start and a silly reason ("Why is he crying behind
  bars?" -> the real reason is ridiculous). Friends, a teacher and a student, a boss, a beggar, a prisoner, a waiter.
- Title and header: a curiosity question or a teaser with an emoji, e.g. "Why Is He Crying Behind Bars? 😂",
  "He Bought 3 Boxes for Nothing... 😂", "The Beggar Who Takes a Lunch Break! 😂".
- Hashtags: StickmanComedy, AnimatedComedy, 2DAnimation, FunnyShorts, ComedyReels, PlotTwist, one topic tag, USA, UK.
""".trimEnd()

    /**
     * 3.33: SHOTS pro (146K followers, Hindi/Hinglish): 20-95 s desi relatable comedy (husband and wife, in-laws,
     * begging the boss for leave, school, a neta), Hinglish titles with 😁🫣, "Tags your friends", "Wait for end".
     * Their voices are other creators' audio; the app makes its own Hindi voices instead.
     */
    private val DESI = """
THE STYLE (the owner's reference page SHOTS pro: desi relatable comedy for India and South Asia):
- Everyday desi life: husband and wife (biwi ka shak), mummy and in-laws (sasural), begging the boss for leave
  (chutti), a teacher and a student, a neta's promises, friends, a shopkeeper, a mistri. Relatable, light satire.
- Every spoken "say" line is natural, everyday spoken HINDI written in Devanagari (common English words such as
  office, boss, phone, sorry are fine, written in Devanagari): Hindi voices read it aloud. Short, punchy lines.
- "emphasis": the funniest word of the line, copied exactly from the Devanagari "say".
- "title", "header", "titles" and "teaser" in Roman Hinglish with 😁🫣, e.g. "Please Sir Chutti De Do 😁🫣",
  "Biwi Shak Karti Hai 😁🫣", "Wait For End 😂"; teaser ends with "Tag your friends 😁🫣".
- Names: common Indian first names (Ramesh, Pinky, Sharma ji, Raju, Sunita).
- Hashtags: comedy, funny, trending, explore, fyp, relatable, desi, 2danimation, one topic tag (shadi, corporate...).
""".trimEnd()

    /** Words spoken in a skit. */
    fun words(scenes: List<Scene>) = scenes.sumOf { s -> s.say.split(Regex("\\s+")).count { it.isNotBlank() } }

    /**
     * Applies the writer's answer to [p]. Repairs what a weak model gets wrong instead of failing: speakers in range,
     * known poses, a laugh ending, one time card at most, a query on every line. Throws only when it is not a skit.
     */
    fun apply(p: Project, o: JSONObject) {
        val castIn = objects(o.optJSONArray("cast")).mapIndexedNotNull { i, c ->
            val name = c.optString("name").trim().take(16).ifBlank { return@mapIndexedNotNull null }
            val gender = c.optString("gender").lowercase().let { if (it.startsWith("f")) "female" else "male" }
            val age = c.optString("age").lowercase().let { if (it in setOf("kid", "old")) it else "adult" }
            val shirt = c.optString("shirt").trim().takeIf { Regex("#[0-9a-fA-F]{6}").matches(it) } ?: SHIRTS[i % SHIRTS.size]
            "$name|$gender|$age|$shirt"
        }.take(3).ifEmpty { listOf("Sam|male|adult|${SHIRTS[0]}", "Mia|female|adult|${SHIRTS[1]}") }
        val scenes = objects(o.optJSONArray("scenes")).map { Scene.fromJson(it) }.filter { it.say.isNotBlank() }.toMutableList()
        // 3.35 (owner: "only one side is speaking"): a skit always has at least two characters who really talk.
        var cast = castIn
        if (cast.size < 2) {
            val first = cast.first().split('|')
            val female = first.getOrNull(1) != "female"
            cast = cast + listOf(if (female) "Mia|female|adult|${SHIRTS[1]}" else "Sam|male|adult|${SHIRTS[0]}")
        }
        if (scenes.size >= 2 && scenes.map { it.speaker.coerceAtLeast(0) }.distinct().size < 2)
            scenes.forEachIndexed { i, sc -> if (sc.type != "laugh") sc.speaker = i % 2 }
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
            if (s.sfx !in ComedyBook.SFX) s.sfx = ""
        }
        // 3.34: comedy effects stay special: never two lines in a row, at most 5 in a skit.
        var used = 0
        for ((i, sc) in scenes.withIndex()) {
            if (sc.sfx.isBlank()) continue
            if (used >= 5 || (i > 0 && scenes[i - 1].sfx.isNotBlank())) sc.sfx = "" else used++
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
        // 🫣 (2021) shows as an empty box on older phones; the banner drawn into the video uses 🤭 instead.
        p.header = o.optString("header").trim().take(60).ifBlank { p.title.take(40) + " 😂😂" }.replace("\uD83E\uDEE3", "\uD83E\uDD2D")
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
        if (p.scenes.count { it.type == "skit" } < 5) out += "Use at least 6 lines of quick back-and-forth before the laugh."
        out += dialogue(p)
        if (p.scenes.any { it.say.split(Regex("\\s+")).size > 18 }) out += "Keep every line at most 14 words."
        out += ComedyBook.lame(p.scenes.map { it.say })
        return out
    }

    /** 3.35: the skit must be a real conversation: every character talks, speakers alternate. */
    fun dialogue(p: Project): List<String> {
        val out = ArrayList<String>()
        val lines = p.scenes.filter { it.type != "laugh" }
        val counts = p.cast.indices.map { k -> lines.count { it.speaker == k } }
        if (counts.any { it < 2 }) out += "Every character must speak at least 2 lines; make it a real back-and-forth conversation."
        var run = 1
        for (i in 1 until lines.size) { run = if (lines[i].speaker == lines[i - 1].speaker) run + 1 else 1; if (run > 2) { out += "Speakers must alternate: never more than 2 lines in a row by one character."; break } }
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
