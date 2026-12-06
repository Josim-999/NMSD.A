package com.videostudio.app.ai

import com.videostudio.app.data.Project
import kotlin.math.abs

/**
 * 3.34 (owner: "make it one of the best comedy platforms; it has to make people laugh; no lame jokes; many languages;
 * the standard rules of short-form comedy on Facebook, YouTube, Instagram and TikTok").
 *
 * What professional comedy writing and humour research agree on, written as rules the skit writer must follow:
 * - Benign violation (McGraw & Warren): people laugh when something is wrong (a broken rule, a threat to dignity or
 *   expectation) AND safe at the same time. Too safe = boring; too mean = offensive.
 * - Incongruity and its resolution (Koestler, Suls): the punchline re-reads the setup in a second, hidden meaning;
 *   the laugh comes when the viewer "gets it". So: hide the turn (misdirection), never explain it.
 * - Joke mechanics (stand-up and sitcom writers): setup -> punchline; rule of three (two set a pattern, the third
 *   breaks it); punch word LAST; cut every word that does not build the expectation; specific beats generic
 *   ("a Rottweiler", not "a dog"); tags (extra laughs on the same idea); callbacks (an early line returns later with a
 *   new meaning).
 * - Sketch (UCB "game of the scene"): ONE unusual thing, a straight man who reacts like a normal person, and every
 *   beat heightens that unusual thing a step further, not too fast and not too slow.
 * - What makes jokes lame (comedy editors): predictable endings, "comedy clams" everyone has heard, puns used as
 *   the joke, explaining the joke, randomness with no logic, and punching down.
 * - Short form (TikTok, Reels, Shorts, Facebook): a hook in the first 1-2 seconds; 15-40 s; recognisable "POV" /
 *   "When..." relatable situations; exaggerated reactions; a payoff people replay and tag friends on; captions for
 *   sound-off viewers; an original idea (YouTube's July 2025 rule demonetises generic templated AI content), and the
 *   platforms' community rules (no hate, harassment, sexual content or dangerous acts).
 */
object ComedyBook {

    /** The rules every skit follows (put into the writer's prompt). */
    val CRAFT = """
COMEDY RULES (follow all of them; this is what professional comedy writers do):
1. Benign violation: something is clearly WRONG (a broken rule, a silly lie, lost dignity, a huge overreaction, a
   ridiculous logic) but nobody is really hurt. Laugh WITH people, never at who they are.
2. ONE game: one unusual behaviour or idea drives the whole skit. A straight character reacts like a normal person
   ("What?!", "Are you serious?") so the viewer feels how crazy it is.
3. Heighten: every line pushes that one game a step further (rule of three: two lines set a pattern, the third
   breaks it). Each beat bigger than the last. Never repeat the same beat.
4. Hide the turn: the setup must make viewers expect A; the twist reveals B, which was hidden in the setup all along.
   It must make sense in hindsight (surprise + "oh!"), not random nonsense.
5. Punch word LAST: the twist line ENDS on the word that flips the meaning. Nothing after it. Short and deadpan.
   Put a short beat "..." before the twist so it lands.
6. Specific beats generic: real details (a brand-new iPhone 15, Sharma ji's son, 3 boxes of samosas) are funnier
   than vague ones (a phone, a boy, some food).
7. After the twist: one tag (an extra laugh on the same idea, or a callback to line 1 with a new meaning), then the
   laughing ending. Every line must earn a smile; no filler lines.
8. Real people, real feelings: everyday situations everyone has lived (family, school, work, friends, money, love,
   food, phones). Characters want something badly; comedy comes from them trying too hard.
NEVER (lame): puns or wordplay as the joke, famous old jokes ("why did the chicken", knock-knock, "what do you call
a..."), "that's what she said", explaining the joke ("get it?", "because it's funny"), random nonsense, a twist the
viewer saw coming, insults about looks, race, religion, gender, caste, disability or nationality, swearing, sexual jokes.
""".trimEnd()

    /** A proven short-form comedy format; one is picked per video so videos never feel the same. */
    data class Format(val id: String, val rule: String, val heart: Boolean = false)

    val FORMATS = listOf(
        Format("literal", "THE LITERAL ANSWER: one character takes a normal request or saying 100% literally, and each time they do it gets worse; the last literal answer is the most logical and the most absurd."),
        Format("escalation", "THE MISUNDERSTANDING THAT GROWS: two characters talk about two different things without knowing it; every line fits both meanings and gets more alarming; the twist reveals what each one meant."),
        Format("reversal", "THE ROLE REVERSAL: the person who should be in charge (parent, teacher, boss, doctor, police) is the childish one, and the kid/student/employee/patient is the calm adult."),
        Format("expectation", "EXPECTATION VS REALITY: the character proudly sets up a big plan or a big promise; reality answers line by line; the twist is the tiny pathetic result."),
        Format("confession", "THE DEADPAN CONFESSION: something strange looks serious (crying, hiding, running, a fight); the reason, said calmly at the end, is tiny and silly and changes everything we saw."),
        Format("excuses", "THE EXCUSE LADDER: a character gives bigger and bigger excuses (rule of three); the final, true reason is the smallest and most honest one."),
        Format("expert", "THE WRONG EXPERT: the one person who should know (a doctor, a teacher, a pilot, a chef, a lawyer) is confidently, hilariously wrong, and the normal person slowly realises it."),
        Format("honest", "THE BRUTALLY HONEST ONE: one character says exactly what everyone secretly thinks in a polite situation (interview, wedding, date, meeting the in-laws), and it keeps getting worse."),
        Format("overreaction", "TINY PROBLEM, HUGE DRAMA: a tiny everyday problem (low battery, last slice of pizza, Wi-Fi gone, a lost charger) gets treated like a movie tragedy; the straight man brings logic; the twist tops it."),
        Format("callback", "THE CALLBACK TRAP: line 1 sounds normal; at the end the same words come back and mean something totally different and funnier."),
        Format("pov", "THE RELATABLE 'WHEN...': a moment everyone knows (mom finds the report card, the boss calls on a holiday, the delivery guy at the wrong door), played true to life and pushed one step past real."),
        Format("smart", "THE SMART COMEBACK: a bully, a scammer or a show-off seems to win; the quiet character wins with one clever, logical line at the end."),
        Format("heart", "FUNNY WITH HEART: it starts funny, turns sweet or emotional for one moment (a parent's sacrifice, a friend's loyalty, a pet's love), then the last line flips it back into a big laugh. Warm, never sad at the end.", heart = true),
        Format("heart_reveal", "THE SWEET REVEAL: a character acts strange, rude or selfish for the whole skit; the twist shows the kind reason (a surprise, a gift, a sacrifice); the tag makes everyone laugh.", heart = true),
    )

    /** The format of [p], fixed by its id so a rewrite keeps the same format. */
    fun format(p: Project): Format = FORMATS[abs((p.id + p.topic).hashCode()) % FORMATS.size]

    /** A skit language: the writer writes in it, and natural voices of that language read it. */
    data class Lang(val code: String, val name: String, val flag: String, val male: String, val female: String, val culture: String, val rtl: Boolean = false)

    /**
     * Languages a skit can be written in (not translated: written by the comedian in that language, with its own
     * names, places and everyday life). Hindi uses the desi style from SHOTS pro (FunSkit.DESI).
     */
    val LANGS = listOf(
        Lang("en", "English", "🇺🇸", "en-US-AndrewMultilingualNeural", "en-US-AvaMultilingualNeural", ""),
        Lang("hi", "Hindi", "🇮🇳", "hi-IN-MadhurNeural", "hi-IN-SwaraNeural", ""),
        Lang("es", "Spanish", "🇲🇽", "es-MX-JorgeNeural", "es-MX-DaliaNeural",
            "Latin American everyday life: la mamá with the chancla, the abuela who overfeeds everyone, the cousin who never pays back, the vecino, fútbol, the boss and the quincena. Names: Juan, Lupita, Don Ramón, Carlos, Sofía."),
        Lang("pt", "Portuguese", "🇧🇷", "pt-BR-AntonioNeural", "pt-BR-FranciscaNeural",
            "Brazilian everyday life, playful and warm: mãe brava, the tio do pavê with bad jokes at family lunch, futebol, the group chat, the Uber driver, the boss, Monday at work. Names: João, Ana, Seu Jorge, Juliana, Pedro."),
        Lang("ar", "Arabic", "🇪🇬", "ar-EG-ShakirNeural", "ar-EG-SalmaNeural",
            "Egyptian Arabic (the language of Arab comedy films), spoken and natural: the strict mama, the khalto who asks when you will marry, exams and the thanaweya amma, the taxi, the neighbour, the street vendor, the boss. Names: Ahmed, Mona, Hassan, Amr, Salma.", rtl = true),
        Lang("id", "Indonesian", "🇮🇩", "id-ID-ArdiNeural", "id-ID-GadisNeural",
            "Indonesian everyday life, gentle and self-mocking: emak, ojek online, kos-kosan, warung, mudik, kerja kantoran, teman yang suka ngutang. Casual spoken Bahasa (gue/lu is fine). Names: Budi, Siti, Pak RT, Dewi, Andi."),
        Lang("fr", "French", "🇫🇷", "fr-FR-HenriNeural", "fr-FR-DeniseNeural",
            "French everyday life: the boulangerie, the grève, the boss, the belle-mère, the neighbour who complains, the colleague on vacation in August. Dry, ironic wit. Names: Julien, Camille, Monsieur Dupont, Léa, Hugo."),
        Lang("bn", "Bengali", "🇧🇩", "bn-IN-BashkarNeural", "bn-IN-TanishaaNeural",
            "Bengali everyday life: maa and fish curry, the strict baba, exams, the para adda, the cricket-mad cousin, the boss, the rickshaw. Write in Bengali script, spoken style. Names: Rahul, Mitu, Babu, Rina, Sourav."),
        Lang("ur", "Urdu", "🇵🇰", "ur-PK-AsadNeural", "ur-PK-UzmaNeural",
            "Pakistani everyday life: ammi's chappal, the rishta aunty, load-shedding, chai, cricket, the boss, the rickshaw wala. Write in Urdu script, spoken style. Names: Ali, Sana, Chaudhry sahab, Ayesha, Bilal.", rtl = true),
        Lang("de", "German", "🇩🇪", "de-DE-ConradNeural", "de-DE-KatjaNeural",
            "German everyday life: rules and punctuality taken too seriously, the Deutsche Bahn delay, the neighbour and the Mülltrennung, the office, the Oma. Dry deadpan. Names: Lukas, Anna, Herr Müller, Lena, Jonas."),
        Lang("tr", "Turkish", "🇹🇷", "tr-TR-AhmetNeural", "tr-TR-EmelNeural",
            "Turkish everyday life: anne and the terlik, misafir (guests), çay, the komşu, exams, the taxi driver, the boss. Names: Mehmet, Ayşe, Hasan amca, Zeynep, Emre."),
        Lang("fil", "Filipino", "🇵🇭", "fil-PH-AngeloNeural", "fil-PH-BlessicaNeural",
            "Filipino everyday life (Taglish is fine): nanay, the tita who asks about your love life, jeepney, rice with everything, the barkada, the boss, the sari-sari store. Names: Juan, Maria, Tito Boy, Ate Joy, Paolo."),
    )

    fun lang(code: String): Lang = LANGS.firstOrNull { it.code == code } ?: LANGS.first()

    /** The language of a skit, from its stored language name. */
    fun langOf(p: Project): Lang = LANGS.firstOrNull { p.language.equals(it.name, ignoreCase = true) } ?: LANGS.first()

    /** The prompt block for a skit written natively in a language other than English and Hindi. */
    fun languageBlock(l: Lang): String = """
LANGUAGE: write the whole skit natively in ${l.name} (do not translate an English joke; be a ${l.name} comedian).
- Every spoken "say" line is natural, everyday spoken ${l.name} as people really talk, in its own script.
- "emphasis": the funniest word of the line, copied exactly from the "say".
- "title", "header", "titles", "teaser", "description" and "comment_question" in ${l.name}.
- Local life and humour: ${l.culture}
- Hashtags: comedy, funny, fyp, reels, the ${l.name} words for comedy and funny, one topic tag.
""".trimEnd()

    /** Sound effects the writer can put on a line (the app makes every one of them itself). */
    val SFX = listOf("rimshot", "crickets", "gasp", "sting", "aww", "applause", "slide", "ding", "thud", "violin", "boing", "scratch", "wah", "laugh", "silence")

    val SFX_RULES = """
- "sfx": a comedy sound effect for the line, or "" (most lines have none; use 3-5 in the whole skit, never two in a row):
  "silence" (music stops for an awkward beat), "crickets" (awkward silence after a bad answer), "gasp" (the audience
  goes "ooh!"), "sting" (dramatic "dun dun DUN!" on a fake-serious reveal), "aww" (audience "awww" on a sweet
  moment), "violin" (sad violin on fake drama or a sad moment), "slide" (slide whistle on a silly move or a fall
  of pride), "boing" (cartoon spring on a jump or a shock), "thud" (someone falls or gets hit, cartoon style),
  "ding" (an idea, a right answer), "wah" (sad trombone after a fail), "rimshot" (ba-dum-tss right after a cheeky
  one-liner), "applause" (a proud moment or a win), "scratch" (record scratch: everything stops), "laugh" (audience laughs).
""".trimEnd()

    private val CLAMS = listOf(
        Regex("why did the chicken", RegexOption.IGNORE_CASE),
        Regex("knock[ ,-]*knock", RegexOption.IGNORE_CASE),
        Regex("that'?s what she said", RegexOption.IGNORE_CASE),
        Regex("what do you call a", RegexOption.IGNORE_CASE),
        Regex("\\bget it\\?", RegexOption.IGNORE_CASE),
        Regex("\\b(it'?s|that'?s) a joke\\b", RegexOption.IGNORE_CASE),
        Regex("\\bpun intended\\b", RegexOption.IGNORE_CASE),
        Regex("\\bdad joke\\b", RegexOption.IGNORE_CASE),
    )

    /** Lame-joke problems a rewrite must fix (no AI call: plain checks of the lines). */
    fun lame(lines: List<String>): List<String> {
        val out = ArrayList<String>()
        val all = lines.joinToString("\n")
        if (CLAMS.any { it.containsMatchIn(all) })
            out += "It uses a famous old joke or explains the joke; write a fresh, surprising twist instead and never explain it."
        val norm = lines.map { it.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), "").trim() }.filter { it.split(' ').size >= 3 }
        if (norm.size - norm.distinct().size >= 2) out += "Lines repeat the same beat; every line must heighten the joke a step further."
        return out
    }
}
