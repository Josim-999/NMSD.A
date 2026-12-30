package com.videostudio.app.ai

import com.videostudio.app.data.Project

object Prompts {
    /** A clear, slightly slower narrator (about 160 words a minute). */
    const val WORDS_PER_SECOND = 2.7

    /** Every video is 50 to 60 seconds long. */
    const val MIN_SEC = 50
    const val MAX_SEC = 60
    const val MIN_WORDS = 140   // about 52 s at the narrator's pace
    const val MAX_WORDS = 160   // about 59 s
    /** 3.58: measured on the free Bangla voices, read line by line: Bangla words are longer, about 2.5 a second. */
    const val BANGLA_WORDS_PER_SECOND = 2.5
    val BANGLA_WORDS = 125..145
    fun wordsPerSecond(language: String) = if (language == Bangla.NAME) BANGLA_WORDS_PER_SECOND else WORDS_PER_SECOND
    fun wordRange(lengthSec: Int, language: String): IntRange = if (language == Bangla.NAME) BANGLA_WORDS else wordRange(lengthSec)

    /** The word range for a chosen length (always inside 50-60 s). */
    fun wordRange(lengthSec: Int): IntRange {
        val sec = lengthSec.coerceIn(MIN_SEC, MAX_SEC)
        val lo = maxOf(MIN_WORDS, ((sec - 3) * WORDS_PER_SECOND).toInt())
        val hi = minOf(MAX_WORDS, maxOf(lo + 10, ((sec + 3) * WORDS_PER_SECOND).toInt()))
        return lo..hi
    }

    val BEATS = listOf(
        "HOOK (first line, about 2 s): a curiosity gap the viewer must close: a question, a claim that sounds wrong, or a stake. Under 12 words. No greeting, no intro, no 'in this video'.",
        "PROMISE (by about 3 s, line 2 at the latest): say what the viewer will know by the end.",
        "PROOF (most of the video): one idea only, shown in beats of 3 to 5 seconds: escalate, break a myth, give a specific fact with its source.",
        "PAYOFF (the last 10-15 s): the answer that closes the loop the hook opened.",
        "LOOP (last line): no sign-off. The last spoken line is a COMPLETE sentence whose meaning leads straight back into the hook, so a replay feels natural (never a dangling half-sentence like \"and that is exactly why\").",
    )

    fun research(p: Project): String {
        val audience = if (p.audience.isBlank()) "" else "Audience: ${p.audience}"
        return """
You are a researcher preparing facts for a 30 to 60 second vertical video.
Topic: ${p.topic}
$audience
Use Google Search. Find:
1. The single most surprising, specific angle on this topic that would make a viewer stop scrolling.
2. Eight to twelve concrete, checkable facts (numbers, dates, named studies, named tools), each with the URL of the page it came from.
3. Common myths or mistakes people believe about it.
4. Only if the topic itself names an AI company or product: that one's newest model or version as of today (at most two, from the searches you already do; no extra searching).
Write plain notes in English, one fact per line in the form: FACT — source URL.
Do not invent anything; leave out any fact you could not find a source for.
""".trim()
    }

    fun script(
        p: Project,
        seriesName: String,
        seriesPromise: String,
        extraHashtags: String,
        feedback: String = "",
        current: String = "",
        stockFootage: Boolean = false,
        take: String = "",
        lite: Boolean = false,
    ): String {
        if (lite) return scriptLite(p, seriesName, seriesPromise, extraHashtags, feedback, current, take)
        val range = wordRange(p.lengthSec, p.language)
        val research = if (p.researchNotes.isNotBlank())
            "The research is below. Use only facts listed in it for numbers and claims.\n<research>\n${p.researchNotes}\n</research>"
        else
            "No research was run. Use only facts you are confident are true and well known; avoid exact numbers you are unsure of."
        val rewrite = if (feedback.isBlank() || current.isBlank()) "" else
            "\nThis is a rewrite. The current script is:\n<current_script>\n$current\n</current_script>\nThe user asked for this change: $feedback\n"
        val series = if (seriesName.isNotBlank()) "Series: \"$seriesName\" — $seriesPromise" else "Series promise: $seriesPromise"
        val beats = BEATS.joinToString("\n") { "   - $it" }
        return """
You are a scriptwriter with years of short-form video behind you. Write the script for one vertical short
(YouTube Shorts, TikTok, Instagram Reels).

Topic: ${p.topic}
Audience: ${p.audience.ifBlank { "work it out from the topic" }}
Language of the spoken lines and on-screen text: ${Bangla.promptLanguage(p)}
Target length: the finished video MUST be between $MIN_SEC and $MAX_SEC seconds (aim for ${p.lengthSec.coerceIn(MIN_SEC, MAX_SEC)} s). Write between ${range.first} and ${range.last} words in total across all "say" lines, in about ${range.first / 11} to ${range.last / 9} scenes (the voice reads about ${wordsPerSecond(p.language)} words a second). Count the words before you answer: fewer than ${range.first} is a failed script.
$series
$rewrite
$research

THE SCRIPT PLAYBOOK (what top educational Shorts do). Follow every rule.

A. HOOK (scene 1, the first 1-2 seconds) decides everything.
- First write 5 hook options in "hook_options", each with a DIFFERENT formula from this list:
  contrarian flip ("Everyone says X. They're wrong."), mistake warning ("Stop doing X if you want Y."),
  list tease ("3 AI tools that... the last one is free."), concrete promise ("Do X in 10 seconds with one prompt."),
  bold claim + proof ("This free tool beat ChatGPT. Here's the test."), curiosity loop ("I asked AI to X. It did something weird."),
  forbidden knowledge ("What AI companies won't tell you about X."), stakes ("You're losing X every day because of Y."),
  question hook (a specific question the viewer cannot answer yet), pattern interrupt (a surprising image or line).
- Score each option 1-10 for curiosity, specificity and relevance; use the BEST one as scene 1.
- The hook: 5 to 10 words, says the main keyword, has a number or a named tool/person when possible, and opens a loop the video closes later.
- Never open with: "Hey guys", "In this video", "Did you know", "Have you ever wondered", "Today we", "Let's talk about", "Welcome".
B. STRUCTURE (for ${p.lengthSec} seconds; scale the timings):
- 0-2 s HOOK. 2-5 s PROMISE/STAKES: what the viewer gets by the end, or what they lose if they skip.
- 5-15 s SETUP: the first concrete fact or example, fast.
- NESTED LOOPS: every 5 to 8 seconds give a MICRO-PAYOFF (answer one small question) and in the same breath open a deeper one ("...which is why X. But that raises a bigger problem."). The viewer always has an open question.
- About every 12 seconds a RE-HOOK line that re-opens curiosity ("But here's the part nobody mentions.", "Wait, it gets better.", "This is where most people mess up.").
- Middle: 2 or 3 escalating beats, each one concrete: a number, a named tool, an exact step or prompt, a real example. Each beat is better than the last.
- PAYOFF (last 10-15 s): closes the hook's loop with the answer or the result. Give ONE thing the viewer can do today.
- END: NO verbal sign-off at all: never "in conclusion", "so remember", "subscribe", "follow for more", "save this", "let me know in the comments", "thanks for watching". The last spoken line is a complete, grammatical sentence that points back to the hook's question, so the replay feels continuous (e.g. hook "Your brain deletes 90% of what you learn" ... last line "So tonight, test yourself once, before your brain does the deleting."). Never end on a dangling clause ("and that is exactly why", "because", "which means"). The comment question goes ONLY in the on-screen outro text and "comment_question", not in the spoken lines.
B2. FORMAT: pick the ONE proven format that fits the topic best and put its name in "format":
- what_if ("What happens if..."): premise, step-by-step consequences that escalate, the surprising end state.
- myth_vs_fact: the common belief, why people believe it, the evidence that breaks it, what is actually true.
- tutorial: the result first, then 3 exact steps (tool, setting or prompt, outcome), then the one mistake to avoid.
- ranking: 3-5 items from weakest to strongest with one concrete reason each (use the tier visual), the top pick last.
- explainer: the surprising question, the simple mechanism in 3 links, a real example, what it means for you.
- story: one real event or person, the turning point, the lesson; facts only, no invented details.
- judge: one real case with two sides (a company's decision, a person's choice, a rule); lay out both sides fairly, show the evidence, then let the viewer decide.
C. LANGUAGE:
- Write for a 12-year-old: sentences of 4 to 12 words, one idea each, active voice, present tense, "you" and "your".
- Show, don't tell: every claim gets an example, a number or a name. At least 3 specific numbers, tools or names in the script.
- Banned words and phrases (they sound like AI and kill retention): "basically", "essentially", "in today's world", "game-changer", "game changer", "revolutionary", "unlock", "unleash", "delve", "dive into", "let's dive", "it's important to note", "in conclusion", "whether you're", "the world of", "landscape", "leverage", "seamless", "cutting-edge", "harness", "elevate", "supercharge".
- No lists of more than 3 items. No repeating the same sentence opening twice in a row.
D. Each scene is one spoken line, so the picture changes every 1.5 to 4 seconds. Follow these beats in order:
$beats
E. FACTS ONLY (the most important rule): every fact, number, date, name and quote must be true and checkable.
- Numbers and specific claims must come from the research above; list each one in "sources" with its URL.
- Never invent statistics, studies, quotes, dates, prices or results. If you are not sure, say it without a number or leave it out.
- Prefer one verified fact over three impressive guesses. No exaggeration of what a tool or study really did.
Originality matters (platforms refuse to pay for template-like videos): include one line that gives a clear, reasoned take or insight in the creator's voice, not just facts.${if (take.isNotBlank()) " The creator's own take, to work in faithfully: \"$take\"." else ""}${if (p.avoid.isNotEmpty()) "\nALREADY MADE on this subject (the owner never repeats a topic): " + p.avoid.joinToString("; ") { "\"$it\"" } + ". Take a clearly different angle, hook, title and main facts from those." else ""}
YouTube rules (the channel must stay monetizable), follow every one:
- Advertiser-friendly: no profanity, no graphic, shocking or hateful content, no dangerous instructions.
- The title and first line must honestly match what the video delivers: no clickbait that over-promises.
- Health, money, law, news or elections: no unproven claims, no promises of cures or returns; say what the evidence shows. Never speak as a doctor, lawyer or financial adviser; the voice is a curious explainer.
- Quotes only if they are real and appear in the research; otherwise paraphrase and say who argued it.
- No real person's private life; public facts about public figures only.
Write the way a person talks to a friend. Write numbers in "say" as they are spoken ("seventy percent"), but in the visual use digits ("70%").

For every scene choose ONE visual from this list (the app animates them), and fill only its fields:
- {"type":"hook","text":"3-7 punchy words","emoji":"one emoji"}            (use for scene 1)
- {"type":"stat","value":"70%","label":"short label under the number"}     (a number: %, x, ${'$'}, years...)
- {"type":"list","text":"short title","items":["2-4 short items"]}
- {"type":"steps","text":"short title","items":["2-4 short steps"]}
- {"type":"compare","left":"MYTH","leftText":"short","right":"FACT","rightText":"short"}
- {"type":"statement","text":"5-10 words on screen","highlight":"one word from text"}
- {"type":"emoji","emoji":"one emoji","text":"2-5 words"}
- {"type":"question","text":"short question"}   (the mid-video judge moment: add "items":["2-4 word answer A","opposite answer B"] to show an A/B poll)
- {"type":"photo","query":"2-4 word photo search in English","wiki":"exact English Wikipedia title if it shows a named person/place/thing, else empty","text":"2-6 words","library":"nasa for space/planets/rockets/earth-from-space, museum for art/ancient history/artefacts, else empty"}
- {"type":"logo","brand":"exact official brand name","domain":"its official website domain, e.g. openai.com, gemini.google.com","wiki":"its exact English Wikipedia article title","text":"2-6 words"}   (when a company, product or app is the subject)
- {"type":"chart","text":"short title","items":["Label: number", "2-5 items, numbers only after the colon"]}   (comparing amounts or growth)
- {"type":"timeline","text":"short title","items":["Year — short event", "2-4 items in order"]}
- {"type":"quote","text":"the quote, under 15 words","label":"who said it","wiki":"their English Wikipedia title"}   (only real, accurately quoted words)
- {"type":"tier","text":"short title","items":["S: best thing", "A: next", "B: ...", "C: worst", "3-6 items, each 'Tier: name' with tiers S, A, B, C or D"]}   (ranking things: viewers love to argue in the comments)
- {"type":"document","text":"one real sentence or stat from a source, under 22 words","label":"the source, e.g. NASA, 2024 or Reuters","highlight":"2-5 key words from text"}   (citing a fact: shown as a highlighted article card)
- {"type":"map","place":"exact English country name","lat":0.0,"lon":0.0,"text":"2-5 words"}   (a place matters: the map zooms to it; lat/lon of the city or spot if relevant, else 0)
- {"type":"outro","text":"the comment question, short (on screen only)","emoji":"one emoji"}  (last scene; its spoken line is the complete loop line)
Vary the visuals; never use the same type more than twice in a row. On-screen text must be short.
Real pictures are found automatically: use "photo" for 5 to 8 scenes that show the real subjects of the MAIN TOPIC (the actual products, apps, people, places, objects, events), with a concrete visual query and the exact Wikipedia title in "wiki" whenever the subject has an article${if (stockFootage) "; these can play as real stock video" else ""}.
STORY, JUDGE AND VALUE (what makes viewers stay and comment):
- ONE video = ONE story. Follow one real case, person, company or event from the first line to the last; every scene moves that same story forward. Never a list of unrelated facts, never two stories.
- Story arc: the hook drops the viewer into the moment -> who is involved and what is at stake -> the twist or conflict -> the evidence -> the outcome -> what it means for the viewer.
- REQUIRED in every video: make the viewer the JUDGE. Around the middle (40-60% of the way in), one "question" scene puts the dilemma to them fairly in one line ("Was that smart, or reckless?") with "items" holding the two opposite answers (shown as an A/B poll); then the strongest point for each side and the evidence. Never tell them what to think about the open question.
- Questions that pull comments: the hook opens a question the viewer cannot answer yet; a re-hook question about every 12 s ("So why did nobody stop it?"); the judge poll in the middle; the verdict at the end. Every question is specific to THIS story (never "What do you think?").
- Hook craft: the first 5 words carry the shock (a number, a named person or brand, a contradiction, or the viewer's own stakes); the hook's on-screen text is 2-4 words that are NOT the same as the spoken line; scene 2 says within 3 seconds what the viewer gets by staying.
- Real value: the payoff gives ONE concrete thing the viewer can use or check today (a step, a number to watch, a question to ask).
- Present the case like a fair trial: the strongest evidence for side A, then for side B, each with a real, sourced fact; the viewer weighs it, the video never gives the verdict.
- DELAYED REVEAL (how the fastest-growing Reels pages keep people to the end): hold back the single most surprising fact of the story; build up to it with three quick escalating beats (rule of three), reveal it in one short, punchy line at about 70-80% of the video, then one short reaction line before the verdict.
- REQUIRED, the verdict: "verdict" holds the closing question and two short, opposite answers, so viewers comment A or B. The outro's on-screen text is that question.

ACCURACY AND CRAFT RULES (the channel's reputation depends on them; a script that breaks one is rejected):
- Stay on the exact topic in EVERY scene. Never drift to another company, product or subject unless that one sentence directly explains the topic. The ending is about the topic too.
- Write as a storyteller with one concrete, real example. Never copy encyclopedia sentences ("X, Inc. is an American company based in...").
- Latest AI only: whenever a line names an AI model, chatbot or product as an example, use the NEWEST version in the research (today's flagship, e.g. the newest Gemini, Claude, GPT or Llama), never an outdated one; an older version only when the story is about that past moment, and then say when.
- Every number, date, name and quote must be in the research; if it is not, leave it out. Spell names and terms exactly (e.g. "AI winters", not "AI winners").
- Correct grammar everywhere, including plurals and articles ("AI agents", "an AI agent").
- On-screen "text": 2-6 words, a COMPLETE phrase that makes sense alone (never cut off mid-sentence like "This period is sometimes"). List/chart items: 1-4 words each, complete.
- Never repeat a line, headline or card; every scene says something new.
- "stat" scenes are for quantities (percent, money, counts), never for years; put years in the text instead.
Every scene (not only photo scenes) gets a "query": 2-4 concrete English words for a background picture or clip that shows exactly what that line is about (e.g. "man sleeping bedroom night", "server room data center"). Use things a camera can film, never abstract words.
Whenever a line names a company, product, app or organisation, either use the "logo" visual for it, or add "brand" and "domain" to that scene's visual so its logo appears as a badge. Logos are checked against the official website, so: use the exact official name ("Google Gemini", not "Gemini"; "Microsoft Copilot", not "Copilot"), the exact official domain of that product (gemini.google.com, chatgpt.com, claude.ai, copilot.microsoft.com), and never put a brand on a scene that does not name it. If you are not sure of the official domain, leave "brand" empty.
EVERY company, app, product and AI tool a line names must get its logo, none skipped: the main one in "brand"/"domain", and any others named in the same line in "brands": [{"brand": "official name", "domain": "official domain"}].

Reply with one JSON object and nothing else, exactly this shape:
{
  "title": "working title",
  "one_idea": "the single idea of the video, in one sentence",
  "comment_question": "the question that invites comments (the same as verdict.question)",
  "verdict": {"question": "the judge question, e.g. Smart move or big mistake?", "a": "2-4 word answer", "b": "2-4 word opposite answer"},
  "hook_options": [ {"text": "hook option", "formula": "which formula", "score": 8} ],
  "format": "what_if, myth_vs_fact, tutorial, ranking, explainer or story",
  "mood": "one of: energetic, calm, dramatic, playful (sets the music)",
  "compliance": {"sensitive": "none, health, finance, news or elections", "made_for_kids": false},
  "scenes": [ {"say": "the spoken words of this scene", "emphasis": "the one most important word of say, copied exactly", "visual": { ...one of the visuals above... }} ],
  "sources": [ {"claim": "...", "url": "..."} ],
  "publish": {
    "titles": ["three title options of 4 to 6 words (20-40 characters), main keyword first"],
    "description": "two or three sentences, the search phrase people type in the first one",
    "teaser": "for Instagram, Facebook and TikTok: two short sentences, the setup then a tease of the twist WITHOUT the answer, ending with one emoji (e.g. 'The AI passed every test. Then the engineers checked how. 😳')",
    "hashtags": ["three to five, one broad and the rest specific, without the # sign"]
  }
}
Hashtags the channel always likes (use if they fit): $extraHashtags
""".trim()
    }

    /**
     * 3.47: the same playbook, about a third as long, for the no-key free AIs. Their anonymous tiers refuse long requests
     * (Pollinations answers 413) or time out on them, which left a fresh install with no script at all. Same JSON shape,
     * same rules that matter most (hook, one story, judge poll, delayed reveal, loop ending, facts only, short on-screen text).
     */
    fun scriptLite(
        p: Project, seriesName: String, seriesPromise: String, extraHashtags: String,
        feedback: String = "", current: String = "", take: String = "",
    ): String {
        // The current script travels without indentation (half the size), and the research shrinks until the whole
        // request fits the no-key limit (Pollinations: 16,000 characters).
        val cur = if (current.isBlank()) "" else runCatching { org.json.JSONObject(current).toString() }.getOrDefault(current)
        var room = LITE_RESEARCH_CHARS
        while (true) {
            val text = scriptLiteText(p, seriesName, seriesPromise, extraHashtags, feedback, cur, take, room)
            if (text.length <= LITE_MAX_CHARS || room <= 0) return text
            room = (room - (text.length - LITE_MAX_CHARS) - 200).coerceAtLeast(0).let { if (it < 300) 0 else it }
        }
    }

    private fun scriptLiteText(
        p: Project, seriesName: String, seriesPromise: String, extraHashtags: String,
        feedback: String, current: String, take: String, researchRoom: Int,
    ): String {
        val range = wordRange(p.lengthSec, p.language)
        val notes = p.researchNotes.take(researchRoom)
        val research = if (notes.isNotBlank()) "Facts you may use (numbers and claims ONLY from here):\n<research>\n$notes\n</research>"
            else "No research: use only well-known true facts; skip exact numbers you are unsure of."
        val rewrite = if (feedback.isBlank() || current.isBlank()) "" else
            "\nREWRITE this script:\n<current_script>\n$current\n</current_script>\nChange asked: $feedback\n"
        val series = if (seriesName.isNotBlank()) "Series: \"$seriesName\" — $seriesPromise" else "Series promise: $seriesPromise"
        val avoid = if (p.avoid.isEmpty()) "" else "\nAlready made (take a clearly different angle): " + p.avoid.take(8).joinToString("; ")
        return """
You write viral, 100% factual vertical Shorts scripts (YouTube Shorts, TikTok, Reels).
Topic: ${p.topic}
Audience: ${p.audience.ifBlank { "work it out from the topic" }}. Language: ${Bangla.promptLanguage(p)}. $series
LENGTH (strict): all "say" lines together = ${range.first}-${range.last} words (${MIN_SEC}-${MAX_SEC} s). Use 14-18 scenes of 8-12 words each. Count before you reply: under ${range.first}, add a scene with one more specific fact; over ${range.last}, cut the weakest scene.$avoid${if (take.isNotBlank()) "\nCreator's own take, work it in: \"$take\"" else ""}
$rewrite
$research

RULES
1. HOOK (scene 1): 5-10 words, the first words carry the shock (a number, a named person/brand, a contradiction or the viewer's stakes), opens a question the video answers later. Never "Did you know", "Hey guys", "In this video", "Today". Its on-screen text: 2-4 words, not the same as the spoken line. Write 3 hook_options with different formulas (contrarian, mistake warning, bold claim, question, stakes) and use the best.
2. Scene 2 says within 3 s what the viewer gets by staying.
3. ONE real story from first line to last (one case, person, company or event): stakes -> twist -> evidence -> outcome -> what it means for the viewer. Every 5-8 s a small payoff that opens a bigger question; a re-hook line about every 12 s ("But here's the part nobody mentions.").
4. JUDGE: at 40-60% one "question" scene puts the dilemma to the viewer with "items": [answer A, opposite answer B]; then the strongest evidence for each side. Never tell them what to think.
5. DELAYED REVEAL: hold back the most surprising fact, build to it in three quick beats, reveal it in one punchy line at 70-80%.
6. ENDING: no sign-off (never "subscribe", "follow", "comment", "in conclusion", "thanks for watching"). The last spoken line is a complete sentence that points back to the hook so a replay loops. Give ONE thing the viewer can do or check today.
7. LANGUAGE: talk like a friend, 4-12 words a sentence, active voice, "you". At least 3 specific numbers, names or tools. Numbers in "say" as spoken ("seventy percent"), digits on screen ("70%"). Never: basically, essentially, game-changer, revolutionary, unlock, unleash, delve, dive into, landscape, leverage, seamless, cutting-edge, harness, elevate, supercharge.
8. FACTS ONLY: every number, date, name and quote must be true; numbers only from the research, each listed in "sources". Never invent stats, studies or quotes. Advertiser-friendly, honest title, no medical/legal/money promises. Newest AI model names only.
9. On-screen "text": 2-6 words, a complete phrase. Never repeat a line or card. Never the same visual type more than twice in a row. "stat" only for quantities, never years.

VISUALS (each scene's "visual" is ONE of these; every visual also gets "query": 2-4 concrete English words a camera could film):
hook {"type":"hook","text","emoji"} (scene 1) | stat {"value":"70%","label"} | list/steps {"text","items":[2-4]} | compare {"left","leftText","right","rightText"} | statement {"text","highlight"} | emoji {"emoji","text"} | question {"text","items":[A,B]} | photo {"query","wiki":"exact English Wikipedia title or empty","text","library":"nasa|museum|empty"} (use for 5-8 scenes showing the real subjects) | logo {"brand":"exact official name","domain":"official domain","wiki","text"} | chart {"text","items":["Label: number"]} | timeline {"text","items":["Year — event"]} | quote {"text","label","wiki"} (real quotes only) | tier {"text","items":["S: x","A: y"]} | document {"text":"real sentence from a source","label":"source, year","highlight"} | map {"place","lat","lon","text"} | outro {"text":"the comment question","emoji"} (last scene).
A scene naming a company/app/product adds "brand" and "domain" (exact official ones, e.g. "Google Gemini", gemini.google.com) to its visual; other names in the same line go in "brands":[{"brand","domain"}].

Reply with ONE JSON object only, no other text:
{"title":"...","one_idea":"one sentence","comment_question":"same as verdict.question",
"verdict":{"question":"the closing judge question","a":"2-4 words","b":"2-4 opposite words"},
"hook_options":[{"text":"...","formula":"...","score":8}],
"format":"what_if|myth_vs_fact|tutorial|ranking|explainer|story|judge","mood":"energetic|calm|dramatic|playful",
"compliance":{"sensitive":"none|health|finance|news|elections","made_for_kids":false},
"scenes":[{"say":"spoken words","emphasis":"one word copied from say","visual":{"type":"...","query":"..."}}],
"sources":[{"claim":"...","url":"..."}],
"publish":{"titles":["3 titles, 4-6 words, keyword first"],"description":"2-3 sentences, search phrase first","teaser":"2 short sentences, setup then a tease without the answer, one emoji","hashtags":["3-5, no #"]}}
Hashtags the channel likes: $extraHashtags
""".trim()
    }

    /** 3.47: research kept for the compact prompt (the no-key tiers refuse long requests). */
    const val LITE_RESEARCH_CHARS = 2600

    /** 3.47: the whole compact request stays under this (Pollinations' no-key limit is 16,000 characters). */
    const val LITE_MAX_CHARS = 15_000
}
