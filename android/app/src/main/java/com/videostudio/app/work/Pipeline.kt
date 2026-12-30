package com.videostudio.app.work

import com.videostudio.app.compliance.YouTubeCheck
import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.ai.ClaudeStudio
import com.videostudio.app.ai.VisionCheck
import com.videostudio.app.ai.ScriptStudio
import com.videostudio.app.ai.GeminiStudio
import com.videostudio.app.ai.Bangla
import com.videostudio.app.ai.ContentGate
import com.videostudio.app.ai.JudgeMode
import com.videostudio.app.ai.BackupAi
import com.videostudio.app.ai.BuiltInWriter
import com.videostudio.app.ai.MyServer
import com.videostudio.app.ai.WebResearch
import com.videostudio.app.ai.ScriptCheck
import com.videostudio.app.ai.GeminiReply
import com.videostudio.app.render.AnimatedEmoji
import com.videostudio.app.render.Cutout
import com.videostudio.app.render.Segmenter
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.videostudio.app.ai.Gemini
import com.videostudio.app.ai.GeminiError
import com.videostudio.app.ai.GeminiQuotaError
import com.videostudio.app.ai.Logo
import com.videostudio.app.ai.MediaFinder
import com.videostudio.app.ai.Prompts
import com.videostudio.app.ai.Stock
import com.videostudio.app.ai.extractJson
import com.videostudio.app.data.Project
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Scene
import com.videostudio.app.data.Settings
import com.videostudio.app.data.Source
import com.videostudio.app.data.Status
import com.videostudio.app.data.Upload
import com.videostudio.app.data.objects
import com.videostudio.app.data.strings
import com.videostudio.app.render.AudioMix
import com.videostudio.app.render.Look
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.SceneMedia
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.MediaLoad
import com.videostudio.app.render.RenderGate
import com.videostudio.app.render.RenderMode
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.render.Timeline
import com.videostudio.app.render.VideoRenderer
import com.videostudio.app.upload.YouTube
import com.videostudio.app.voice.BanglaVoice
import com.videostudio.app.voice.DeviceTts
import com.videostudio.app.voice.EdgeTts
import com.videostudio.app.voice.Speech
import com.videostudio.app.voice.GeminiTts
import com.videostudio.app.voice.NoNaturalVoice
import com.videostudio.app.voice.VoiceResult
import com.videostudio.app.voice.Voices
import com.videostudio.app.voice.Word
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/** The steps of making a video. Each runs inside a job; [log] and [step] feed the screen. */
class Pipeline(
    private val context: Context,
    private val store: ProjectStore,
    private val settings: Settings,
    private val log: (String) -> Unit,
    private val step: (String, Float?) -> Unit,
    private val cancelled: () -> Boolean,
) {
    private fun gemini() = Gemini(settings.geminiKey, notice = log, autoSwitch = settings.autoSwitchModels)

    /**
     * 3.26 (owner's rule: free first, paid last): the free Gemini keys in turn (projects without billing, same models
     * and Google Search). A used-up key moves to the next at once; null when none could answer.
     */
    private fun freeGemini(prompt: String, json: Boolean, search: Boolean): GeminiReply? {
        for ((i, key) in settings.geminiFreeKeys.withIndex()) {
            if (cancelled() || System.currentTimeMillis() > scriptDeadline - 15_000) return null
            try {
                val g = Gemini(key, notice = log, autoSwitch = false, strict = true, maxWaitMs = 0, scope = "free${i + 1}", callTimeoutSec = 60)
                val r = g.generate(prompt, settings.researchModel, json = json, search = search,
                    fallbacks = listOf(Gemini.PREVIOUS_MAIN, "gemini-3.7-flash", "gemini-flash-latest", settings.scriptModel), thinking = "low")
                log("Free Gemini key ${i + 1} answered (${r.model}).")
                return r
            } catch (e: GeminiError) { log("Free Gemini key ${i + 1}: ${e.message?.take(70)}; next…") }
        }
        return null
    }

    /** 3.26: free first is on and at least one free writer could answer. */
    private fun freeFirstOn() = settings.freeFirst

    fun writeScript(p: Project, feedback: String = "") {
        // The script step has a time limit: slow or overloaded AI services are skipped, and if none answers in
        // time the built-in writer finishes at once, so the video is never held up for long.
        scriptDeadline = System.currentTimeMillis() + SCRIPT_LIMIT_MS
        // Every video is 50-60 s (older projects may still say 30 or 45).
        p.lengthSec = p.lengthSec.coerceIn(Prompts.MIN_SEC, Prompts.MAX_SEC)
        // Premium studios first (live research, writer, editor/fact-checker): Claude with its own key, then
        // Gemini premium (Pro models on the Gemini key). The free chain is only the backup.
        val studios = ArrayList<ScriptStudio>()
        // A key known to be on the free tier skips the premium studio (it only burns the time limit) and goes
        // straight to the proven path below: Gemini research + the free AI chain, exactly like before 3.9.
        // 3.26 (owner): free first; the paid studios (Gemini premium, Claude) only when "Free AIs first" is off.
        if (!freeFirstOn() && settings.geminiPremium && settings.geminiKey.isNotBlank() && Gemini.keyOnFreeTier != true) studios += GeminiStudio(settings.geminiKey, notice = log, preferred = listOf(settings.researchModel, settings.scriptModel))
        // 3.19: Claude (web search, minutes per script) only after the owner's paid Gemini, never in front of it.
        if (!freeFirstOn() && settings.premiumScript && settings.anthropicKey.isNotBlank()) studios += ClaudeStudio(settings.anthropicKey, settings.premiumModel, notice = log)
        for (studio in studios) {
            val done = runCatching { studioScript(p, feedback, studio) }.onFailure {
                if (cancelled()) throw it
                log("${studio.name} studio failed (${it.message?.take(100)}); trying the next writer.")
                if (studio is GeminiStudio && Gemini.keyOnFreeTier == true) log(Gemini.BILLING_HELP)
            }.getOrDefault(false)
            if (done) return
        }
        // The proven path gets its own full time limit (premium attempts above must never use it up).
        scriptDeadline = System.currentTimeMillis() + SCRIPT_LIMIT_MS
        if (p.research && p.researchNotes.isBlank()) {
            step("Researching the topic (Google Search)", null)
            log("Researching with ${settings.researchModel}…")
            // Research is a bonus: if no model has quota left for it, write the script without it.
            val reply = try {
                // 3.26: a free Gemini key first (same Google Search research, no cost); the paid key only if none answers.
                (if (freeFirstOn()) freeGemini(Prompts.research(p), json = false, search = true) else null)
                    ?: gemini().generate(Prompts.research(p), settings.researchModel, search = true, fallbacks = listOf(settings.scriptModel), thinking = "low")
            } catch (e: GeminiError) {
                // 3.52: live internet research with no key (Google News, Wikipedia, Hacker News, the owner's SearXNG, pages read).
                val live = if (settings.liveResearch) runCatching { WebResearch(settings.searchServerUrl).notes(p.topic) }.getOrDefault("") else ""
                // Free, keyless research instead: facts from Wikipedia with their sources.
                val facts = if (live.isNotBlank()) emptyList() else runCatching { BuiltInWriter().facts(p.topic) }.getOrDefault(emptyList())
                if (live.isNotBlank()) {
                    p.researchNotes = live
                    store.save(p)
                    log("Live web research: ${live.lines().size - 1} fresh facts and headlines with sources (no key needed).")
                } else if (facts.isNotEmpty()) {
                    p.researchNotes = facts.joinToString("\n") { "${it.text} — ${it.url}" }
                    store.save(p)
                    log("Gemini research is used up; using ${facts.size} facts from Wikipedia instead.")
                } else log("Research skipped (${e.message?.take(80)}). Writing from general knowledge.")
                null
            }
            if (reply != null) {
                val pages = reply.sources.distinctBy { it.second }.joinToString("\n") { "- ${it.first}: ${it.second}" }
                p.researchNotes = reply.text + if (pages.isNotBlank()) "\n\nPages searched:\n$pages" else ""
                store.save(p)
                log("Research done with ${reply.model} (${reply.sources.size} pages).")
            }
        }
        if (cancelled()) return
        step(if (feedback.isBlank()) "Writing the script" else "Rewriting the script", null)
        log("Writing the script with ${settings.scriptModel}…")
        val current = if (feedback.isBlank()) "" else JSONObject().put("scenes", JSONArray(p.scenes.map { it.toJson() })).toString(1)
        val prompt = Prompts.script(
            p, settings.seriesName, settings.seriesPromise, settings.defaultHashtags, feedback, current,
            stockFootage = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank(),
            take = p.take,
        )
        val litePrompt = Prompts.script(
            p, settings.seriesName, settings.seriesPromise, settings.defaultHashtags, feedback, current,
            stockFootage = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank(),
            take = p.take, lite = true,
        )
        // Never fails: if every free AI is busy, the built-in writer (no AI, no limits) writes it.
        val reply = try {
            bestOfFor = p
            try { scriptReply(prompt, litePrompt) } finally { bestOfFor = null }
        } catch (e: Exception) {
            if (cancelled()) throw e
            // Owner's rule (3.9): no video is ever made from the built-in (non-AI) writer. It only saves a draft
            // to look at; the AI writes the real script again by itself.
            // 3.42: clearer "waiting" — the job is not dead, it resumes by itself when a free AI frees up (3.33/3.40).
            log("Every free AI is busy or used up right now (${e.message?.take(80)}). Saving a draft to look at and waiting — Video Studio tries the free AIs again by itself shortly and finishes the video then; nothing for you to do.")
            runCatching {
                applyScript(p, BuiltInWriter().write(p, settings.defaultHashtags))
                p.writer = BUILT_IN
                p.status = Status.SCRIPTED
                store.save(p)
            }
            // 3.40: "busy for a minute" is not "used up" — say so, and the job retries soon (minutes), not in 20.
            val perMinute = (e as? GeminiQuotaError)?.perMinute == true
            if (perMinute) throw GeminiQuotaError(
                "The free AI was busy for a minute, so the video is not made yet. Video Studio writes it again by itself in a few minutes — no paid AI, nothing for you to do.",
                perMinute = true,
            )
            throw GeminiQuotaError("No AI could write a checked script right now, so no video was made (a draft without AI is saved, not for posting)." +
                if (Gemini.keyOnFreeTier == true) " " + Gemini.BILLING_HELP else "")
        }
        p.writer = reply.model
        applyScript(p, extractJson(reply.text))
        // Quality gate: score against the playbook; below the bar, one targeted rewrite fixes exactly what is wrong.
        var check = ScriptCheck.check(p.scenes, p.lengthSec, research = p.researchNotes, sources = p.sources.map { it.claim + " " + it.url }, language = p.language)
        log("Script score: ${check.score}/100${if (check.issues.isNotEmpty()) " (" + check.issues.size + " things to fix)" else ""}.")
        if (reply.model != BUILT_IN && !check.good) {
            log("Improving it: ${check.issues.joinToString(" ").take(220)}")
            runCatching {
                val current2 = JSONObject().put("scenes", JSONArray(p.scenes.map { it.toJson() })).toString(1)
                val better = scriptReplyBoth { lite -> Prompts.script(
                    p, settings.seriesName, settings.seriesPromise, settings.defaultHashtags,
                    "Rewrite to pass the playbook. Fix ALL of these: " + check.issues.joinToString(" ") +
                        " Keep what already works, keep it about ${(p.lengthSec * Prompts.wordsPerSecond(p.language)).toInt()} words.",
                    current2, stockFootage = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank(), take = p.take, lite = lite) }
                val o = extractJson(better.text)
                val candidate = objects(o.optJSONArray("scenes")).map { Scene.fromJson(it) }.filter { it.say.isNotBlank() }
                val c2 = ScriptCheck.check(candidate, p.lengthSec, research = p.researchNotes, sources = p.sources.map { it.claim + " " + it.url }, language = p.language)
                if (candidate.size >= 3 && c2.score > check.score) {
                    applyScript(p, o)
                    check = c2
                    log("Improved script: ${c2.score}/100.")
                } else log("The rewrite was not better (${c2.score}/100); keeping the first version.")
            }.onFailure { log("Could not improve the script (${it.message?.take(60)}); keeping it.") }
        }
        ensureLength(p, reply.model != BUILT_IN)
        // Content gate: anything that would embarrass the channel goes back to the AI once more.
        ContentGate.dropRepeats(p).takeIf { it > 0 }?.let { log("Removed $it repeated scene(s) instantly.") }
        oneTopic(p)
        val gate = ContentGate.check(p, reply.model, BUILT_IN)
        if (gate.isNotEmpty()) {
            log("Checking accuracy and craft: ${gate.size} point(s); fixing them…")
            fixScript(p, gate + ContentGate.advice(p))
        }
        check = ScriptCheck.check(p.scenes, p.lengthSec, research = p.researchNotes, sources = p.sources.map { it.claim + " " + it.url }, language = p.language)
        p.scriptScore = check.score
        p.status = Status.SCRIPTED
        p.error = ""
        store.save(p)
        val words = p.scenes.sumOf { it.say.split(Regex("\\s+")).size }
        log("Script ready with ${reply.model}: ${p.scenes.size} scenes, $words words.")
    }

    /**
     * Fixes the listed problems with the best AI that answers: the premium editor first, then any free AI with
     * quota left (so one used-up model never blocks a fix). Returns true when the script changed.
     */
    private fun fixScript(p: Project, issues: List<String>, studio: ScriptStudio? = null): Boolean {
        if (issues.isEmpty()) return false
        val editors = ArrayList<ScriptStudio>()
        if (studio != null) editors += studio
        // 3.26: with "Free AIs first" the fix goes to the free chain below (which ends with the paid key), not paid editors.
        if (!freeFirstOn()) {
            if (settings.premiumScript && settings.anthropicKey.isNotBlank() && editors.none { it is ClaudeStudio }) editors += ClaudeStudio(settings.anthropicKey, settings.premiumModel, notice = log)
            if (settings.geminiPremium && settings.geminiKey.isNotBlank() && editors.none { it is GeminiStudio }) editors += GeminiStudio(settings.geminiKey, notice = log, preferred = listOf(settings.researchModel, settings.scriptModel))
        }
        val json = JSONObject().put("scenes", JSONArray(p.scenes.map { it.toJson() }))
            .put("sources", JSONArray(p.sources.map { JSONObject().put("claim", it.claim).put("url", it.url) }))
        for (e in editors) {
            val ok = runCatching {
                val fixed = extractJson(e.edit(json.toString(1), p.researchNotes, issues, Prompts.wordRange(p.lengthSec, p.language)).text)
                if (objects(fixed.optJSONArray("scenes")).size >= 3) { applyScript(p, fixed); true } else false
            }.onFailure { log("${e.name} could not fix it (${it.message?.take(70)}).") }.getOrDefault(false)
            if (ok) return true
        }
        // Free AI chain as the last editor.
        return runCatching {
            scriptDeadline = maxOf(scriptDeadline, System.currentTimeMillis() + 90_000)
            val fixed = scriptReplyBoth { lite -> Prompts.script(
                p, settings.seriesName, settings.seriesPromise, settings.defaultHashtags,
                "Fix ALL of these problems, keep everything else and every fact: " + issues.joinToString(" "),
                JSONObject().put("scenes", JSONArray(p.scenes.map { it.toJson() })).toString(1),
                stockFootage = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank(), take = p.take, lite = lite,
            ) }
            val o = extractJson(fixed.text)
            if (objects(o.optJSONArray("scenes")).size >= 3) { applyScript(p, o); true } else false
        }.onFailure { log("No AI could fix it right now (${it.message?.take(70)}).") }.getOrDefault(false)
    }

    /** The premium three-pass studio. Returns true when the script is ready. */
    private fun studioScript(p: Project, feedback: String, studio: ScriptStudio): Boolean {
        // Fresh research every new script (rewrites reuse the sheet they were written from).
        val t0 = System.currentTimeMillis()
        val times = ArrayList<String>()
        fun lap(label: String, since: Long) { times += "$label ${(System.currentTimeMillis() - since) / 1000} s" }
        if (feedback.isBlank() || !p.researchNotes.startsWith(STUDIO_MARK)) {
            val tr = System.currentTimeMillis()
            step("Researching the live web", null)
            val r = studio.research(p)
            val pages = r.sources.distinctBy { it.second }.take(20).joinToString("\n") { "- ${it.first}: ${it.second}" }
            p.researchNotes = STUDIO_MARK + "\n" + r.text.trim() + if (pages.isNotBlank()) "\n\nPages read:\n$pages" else ""
            store.save(p)
            lap("research", tr)
            log("Research done: ${r.sources.size} pages read (${(System.currentTimeMillis() - tr) / 1000} s).")
        }
        if (cancelled()) return false
        step(if (feedback.isBlank()) "Writing the script (premium)" else "Rewriting the script (premium)", null)
        val current = if (feedback.isBlank()) "" else JSONObject().put("scenes", JSONArray(p.scenes.map { it.toJson() })).toString(1)
        val prompt = Prompts.script(
            p, settings.seriesName, settings.seriesPromise, settings.defaultHashtags, feedback, current,
            stockFootage = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank(), take = p.take,
        )
        val tw = System.currentTimeMillis()
        val draft = extractJson(studio.write(prompt).text)
        lap("draft", tw)
        if (objects(draft.optJSONArray("scenes")).size < 3) throw IllegalStateException("the draft had no scenes")
        applyScript(p, draft)
        val src = { p.sources.map { it.claim + " " + it.url } }
        var check = ScriptCheck.check(p.scenes, p.lengthSec, research = p.researchNotes, sources = src(), language = p.language)
        log("Draft score: ${check.score}/100.")
        if (cancelled()) return false
        // The editor pass runs only when the checks find something (unsourced numbers, craft problems, a low
        // score); a clean draft goes straight on, which saves a full AI round.
        // Speed (3.16): soft advice alone no longer costs a full editor round; one editor pass gets every problem at once.
        // 3.19: repeats are fixed on the spot first (no AI round), and a slow draft skips the editor unless a hard rule fails.
        ContentGate.dropRepeats(p).takeIf { it > 0 }?.let { log("Removed $it repeated scene(s) instantly.") }
        val hard = ContentGate.check(p, "studio", BUILT_IN)
        val needsEdit = hard.isNotEmpty() || JudgeMode.advice(p).isNotEmpty() || (check.score < 80 && System.currentTimeMillis() - t0 < STUDIO_EDIT_BUDGET_MS)
        if (!needsEdit) log("Draft passed every check (${check.score}/100); no editor pass needed.")
        if (needsEdit) step("Editing and fact-checking (premium)", null)
        val te = System.currentTimeMillis()
        if (needsEdit) runCatching {
            val edited = extractJson(studio.edit(draft.toString(1), p.researchNotes, check.issues + hard + ContentGate.advice(p), Prompts.wordRange(p.lengthSec, p.language)).text)
            val scenes = objects(edited.optJSONArray("scenes")).map { Scene.fromJson(it) }.filter { it.say.isNotBlank() }
            if (scenes.size >= 3) {
                applyScript(p, edited)
                check = ScriptCheck.check(p.scenes, p.lengthSec, research = p.researchNotes, sources = src(), language = p.language)
                log("Edited and fact-checked: ${check.score}/100.")
            } else log("The editor's version was incomplete; keeping the draft.")
        }.onFailure { log("Editing pass failed (${it.message?.take(80)}); keeping the draft.") }
        if (needsEdit) lap("editor", te)
        ensureLength(p, true)
        // Content gate: one more fix only for a hard rule that is still broken (accuracy, cut-off text, off-topic);
        // a used-up editor hands over to the next AI.
        for (round in 1..1) {
            ContentGate.dropRepeats(p).takeIf { it > 0 }?.let { log("Removed $it repeated scene(s) instantly.") }
            oneTopic(p)
            val gate = ContentGate.check(p, "studio", BUILT_IN)
            if (gate.isEmpty() || cancelled()) break
            val tf = System.currentTimeMillis()
            log("Accuracy and craft check: ${gate.size} point(s) (${gate.first().take(90)}); fixing them…")
            val fixed = fixScript(p, gate + ContentGate.advice(p), studio)
            lap("fix", tf)
            if (!fixed) break
        }
        val name = studio.name
        p.writer = "$name studio"
        check = ScriptCheck.check(p.scenes, p.lengthSec, research = p.researchNotes, sources = src(), language = p.language)
        p.scriptScore = check.score
        p.status = Status.SCRIPTED
        p.error = ""
        store.save(p)
        log("Script ready with $name: ${p.scenes.size} scenes, ${words(p)} words, ${p.sources.size} sources.")
        log("Script time: ${(System.currentTimeMillis() - t0) / 1000} s (${times.joinToString(", ")}).")
        return true
    }

    private fun words(p: Project) = p.scenes.sumOf { it.say.split(Regex("\\s+")).filter { w -> w.isNotBlank() }.size }

    /**
     * Aims for a 50+ second script: asks the AI once more for a longer version. Never pads with
     * pasted Wikipedia sentences (3.9).
     */
    private fun ensureLength(p: Project, ai: Boolean) {
        val range = Prompts.wordRange(p.lengthSec, p.language)
        // 3.19: a few words short is fine (the voice is a second shorter); only a clearly short script costs an AI round.
        if (words(p) >= (range.first * LENGTH_TOLERANCE).toInt()) return
        if (ai) runCatching {
            val have = words(p)
            log("The script has $have words; a 50-60 s video needs ${range.first}-${range.last}. Asking for a longer version…")
            val current = JSONObject().put("scenes", JSONArray(p.scenes.map { it.toJson() })).toString(1)
            val longer = scriptReplyBoth { lite -> Prompts.script(
                p, settings.seriesName, settings.seriesPromise, settings.defaultHashtags,
                "Too short: $have words. Rewrite to ${range.first}-${range.last} words in total by adding ${maxOf(2, (range.first - have) / 10)} scenes with specific facts, numbers or examples. Keep the hook and the ending.",
                current, stockFootage = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank(), take = p.take, lite = lite) }
            val o = extractJson(longer.text)
            val n = objects(o.optJSONArray("scenes")).sumOf { it.optString("say").split(Regex("\\s+")).filter { w -> w.isNotBlank() }.size }
            if (n > have) applyScript(p, o)
        }.onFailure { log("Could not lengthen with AI (${it.message?.take(60)}).") }
        // 3.9: no more Wikipedia sentences pasted in to pad the length (the specialist's "Frankenstein" scripts).
        // A short script is held at the end for a few seconds, and the gate asks the AI to lengthen it.
        val added = 0
        log("Script length: ${words(p)} words${if (added > 0) " ($added fact scene(s) added)" else ""}.")
    }

    /**
     * Never stuck: the free services with the most room (Z.ai GLM, NVIDIA) go first, then every free
     * Gemini/Gemma model, then Groq, Alibaba Qwen, Mistral, OpenRouter, SiliconFlow, Cloudflare and
     * Pollinations. A used-up service is skipped at once (no waiting) while another one has room.
     */
    /** When the current script step must stop waiting for AI services. */
    @Volatile private var scriptDeadline = Long.MAX_VALUE

    /** 3.47: the full prompt for Gemini and keyed services, the compact one for the no-key free AIs. */
    private fun scriptReplyBoth(make: (Boolean) -> String): GeminiReply = scriptReply(make(false), make(true))

    /** 3.51: the phone's playbook score (ScriptCheck, 0-100) of a raw AI reply, used to keep the best of 3 free scripts. */
    private fun scriptScore(p: Project): (String) -> Int = { text ->
        val scenes = objects(extractJson(text).optJSONArray("scenes")).map { Scene.fromJson(it) }.filter { it.say.isNotBlank() }
        if (scenes.size < 3) -1 else ScriptCheck.check(scenes, p.lengthSec, research = p.researchNotes, sources = p.sources.map { it.claim + " " + it.url }, language = p.language).score
    }

    /** 3.51: set while the first draft is written, so the free race keeps the best of 3 for that project. */
    @Volatile private var bestOfFor: Project? = null

    private fun scriptReply(prompt: String, lite: String = prompt): GeminiReply {
        val score = bestOfFor?.let { scriptScore(it) }
        if (System.currentTimeMillis() > scriptDeadline) throw GeminiQuotaError("The AI services were too slow right now.")
        val isScript = { t: String -> runCatching { extractJson(t).optJSONArray("scenes")?.length() ?: 0 }.getOrDefault(0) >= 3 }
        val all = BackupAi.all(settings.aiKeys())
        val usable = all.filter { it.usable }
        val first = BackupAi(usable.filter { it.id in BackupAi.BIG }, notice = log, deadline = scriptDeadline)
        val rest = BackupAi(usable.filter { it.id !in BackupAi.BIG }, notice = log, deadline = scriptDeadline)
        // Fastest first (3.15): Gemini on the user's key (the newest Flash from Settings first, like the original app),
        // then the big free services, then the rest. A used-up Gemini moves on at once.
        var quota: GeminiQuotaError? = null
        // 3.52, owner's order: the owner's own AI server writes first; off, slow or not set → the engine below, unchanged.
        MyServer.provider(settings.myAiUrl, settings.myAiKey, settings.myAiModel)?.let { mine ->
            val until = minOf(scriptDeadline - 40_000, System.currentTimeMillis() + MyServer.WAIT_MS)
            if (System.currentTimeMillis() < until) {
                BackupAi(listOf(mine), notice = log, deadline = until).generate(prompt, isScript)?.let { log("Script written by your own AI server (${it.model})."); return it }
                log("Your own AI server did not write it in time; using the free AIs.")
            }
        }
        if (freeFirstOn()) {
            // 3.26, the owner's rule: 1) free Gemini keys (same quality), 2) every free AI, three at a time (a race, so it is
            // not slower), 3) the owner's Gemini key (its free tier) only when all free ones failed: scripts never stop.
            fun attemptFree(): GeminiReply? {
                freeGemini(prompt, json = true, search = false)?.let { return it }
                val freeDeadline = minOf(scriptDeadline - 35_000, System.currentTimeMillis() + 75_000)
                if (usable.isNotEmpty() && System.currentTimeMillis() < freeDeadline)
                    BackupAi(usable, notice = log, deadline = freeDeadline, compact = lite, bestOf = score).race(prompt, isScript)?.let { log("Script written by ${it.model} (free${if (score != null) ", best of the free writers" else ""})."); return it }
                if (settings.geminiKey.isNotBlank()) {
                    log("Every free AI is busy or used up; using the paid Gemini key for this one (last resort).")
                    try {
                        return Gemini(settings.geminiKey, notice = log, autoSwitch = settings.autoSwitchModels, maxWaitMs = 30_000)
                            .generate(prompt, settings.researchModel, json = true, fallbacks = listOf(Gemini.PREVIOUS_MAIN, "gemini-3.7-flash", settings.scriptModel), thinking = "low", retryMarked = true)
                    } catch (e: GeminiQuotaError) { quota = e } catch (e: GeminiError) { log("Your Gemini key could not write it (${e.message?.take(60)}).") }
                }
                return null
            }
            attemptFree()?.let { return it }
            // 3.40: everything was only "busy for a minute" (a per-minute limit), not used up. Wait out the cooldown,
            // inside the 150 s budget, and try the free AI again — so one free key really writes it, no paid AI, no dead end.
            if (quota?.perMinute == true) {
                val budget = scriptDeadline - System.currentTimeMillis() - 20_000
                if (budget > 15_000) {
                    val wait = budget.coerceAtMost(65_000)
                    log("The free AI is just busy this minute; waiting ${wait / 1000}s and trying the free AI again (no paid AI used)…")
                    Gemini.forgetQuotas(); BackupAi.forget()  // clear the short "busy" marks so the same free AI is tried again
                    runCatching { Thread.sleep(wait) }
                    if (!cancelled()) { quota = null; attemptFree()?.let { return it } }
                }
            }
        } else if (settings.geminiKey.isNotBlank() && System.currentTimeMillis() < scriptDeadline - 20_000) {
            try {
                val g = Gemini(settings.geminiKey, notice = log, autoSwitch = settings.autoSwitchModels,
                    maxWaitMs = if (usable.isNotEmpty()) 0 else 65_000)
                return g.generate(prompt, settings.researchModel, json = true, fallbacks = listOf(settings.scriptModel), thinking = "low")
            } catch (e: GeminiQuotaError) { quota = e } catch (e: GeminiError) { log("Gemini could not write it (${e.message?.take(60)}); switching to the next AI…") }
            if (quota != null) log("Gemini is out of quota; switching to the next AI…")
        }
        if (!freeFirstOn()) {
            first.generate(prompt, isScript, lite)?.let { log("Script written by ${it.model}."); return it }
            rest.generate(prompt, isScript, lite)?.let { log("Script written by ${it.model}."); return it }
        }
        val missing = all.filter { !it.usable }.map { it.name }
        // 3.46: the no-key writers only rest for their own short wait (45 s, a few minutes), so the job comes back in minutes.
        val soon = quota?.perMinute == true || BackupAi.soonestReadyInMs(usable) < 5 * 60_000
        // 3.37: a fresh install (or a reinstall) has no free keys: say so plainly, with the one-tap fix.
        if (!com.videostudio.app.data.SettingsBackup.hasFreeKeys(context)) throw GeminiQuotaError(
            (quota?.message ?: "No AI could write the script right now.") + " Your free AI keys are missing (the app was installed again, " +
                "which deletes its settings). The no-key free AIs (Pollinations, Kilo, OVH, LLM7…) were all busy this minute; the job waits and " +
                "tries again by itself. For a steady 7-8 videos an hour, restore your keys in Settings → Restore my keys (saved by itself since 3.37).",
            perMinute = soon,
        )
        throw GeminiQuotaError(
            (quota?.message ?: "No AI could write the script right now.") + " The free backup AI services could not answer either." +
                if (missing.isNotEmpty()) " Add a free key for ${missing.take(3).joinToString()} in Settings → Backup AI (Z.ai GLM is free and has the most room)." else "",
            perMinute = soon,
        )
    }

    /** 3.57, owner: one video, one topic. A side story in the finished script is cut on the phone (no AI). */
    private fun oneTopic(p: Project): Int {
        if (p.writer == BUILT_IN) return 0
        val cut = com.videostudio.app.ai.TopicFocus.dropSideStories(p)
        cut.forEach { log("Not about \"${p.topic.take(40)}\", taken out: ${it.take(80)}") }
        return cut.size
    }

    private fun applyScript(p: Project, o: JSONObject) {
        val scenes = objects(o.optJSONArray("scenes")).map { Scene.fromJson(it) }.filter { it.say.isNotBlank() }
        if (scenes.size < 3) throw IllegalStateException("The script came back with only ${scenes.size} scenes. Try again.")
        p.scenes = scenes.toMutableList()
        Bangla.prepare(p) // 3.58: one spelling of every Bangla letter, plain digits for charts
        if (p.scenes.first().type != "hook" && p.scenes.first().text.isBlank()) p.scenes.first().type = "hook"
        p.title = o.optString("title").ifBlank { p.topic }
        settings.addUsedTopic(p.title) // 3.31: the made title joins the no-repeat history too
        p.hookOptions = objects(o.optJSONArray("hook_options"))
            .sortedByDescending { it.optDouble("score", 0.0) }
            .map { it.optString("text").trim() }
            .filter { it.isNotBlank() && !it.equals(p.scenes.first().say.trim(), ignoreCase = true) }
            .take(4)
        p.commentQuestion = o.optString("comment_question")
        // The verdict: two opposite answers shown as A/B cards on the last scene, so viewers comment their verdict.
        o.optJSONObject("verdict")?.let { v ->
            val q = v.optString("question").trim(); val va = v.optString("a").trim(); val vb = v.optString("b").trim()
            if (q.isNotBlank() && p.commentQuestion.isBlank()) p.commentQuestion = q
            val outro = p.scenes.lastOrNull()?.takeIf { it.type == "outro" }
            if (outro != null && va.isNotBlank() && vb.isNotBlank()) {
                outro.items = if (Bangla.has(va + vb)) listOf(Bangla.cut(va, 28), Bangla.cut(vb, 28)) else listOf(va.take(28), vb.take(28))
                if (q.isNotBlank()) outro.text = q
            }
        }
        p.mood = o.optString("mood").lowercase().trim()
        o.optJSONObject("compliance")?.let { c ->
            p.sensitive = c.optString("sensitive").lowercase().trim().takeIf { it in setOf("health", "finance", "news", "elections") } ?: ""
            // Only ever switch "made for kids" on from the script; the creator decides to switch it off.
            if (c.optBoolean("made_for_kids", false)) p.madeForKids = true
        }
        p.sources = objects(o.optJSONArray("sources")).map { Source(it.optString("claim"), it.optString("url")) }
            .filter { it.url.startsWith("http") }
        val publish = o.optJSONObject("publish")
        p.titleOptions = strings(publish?.optJSONArray("titles"))
        p.ytTitle = p.titleOptions.firstOrNull() ?: p.title
        p.description = publish?.optString("description") ?: ""
        p.teaser = publish?.optString("teaser")?.trim()?.take(220) ?: ""
        p.hashtags = strings(publish?.optJSONArray("hashtags")).map { it.removePrefix("#").replace(" ", "") }
        // 3.17: the audience is the judge in every video (mid-video A/B poll + A/B verdict), even when the AI forgot one.
        JudgeMode.ensure(p).takeIf { it.isNotEmpty() }?.let { log("Viewer as judge: added the ${it.joinToString(" and ")} from the script's own question.") }
        if (JudgeMode.distinctEnding(p)) log("The ending's question repeated the poll card; it now asks for the final verdict.")
        ContentGate.tidy(p) // 3.56: full stops and cut-off cards, no AI needed
    }

    fun render(p: Project) {
        val makeStart = System.currentTimeMillis()
        // Content gate: nothing that breaks the accuracy and craft rules is ever made into a video.
        val tidied = ContentGate.tidy(p)
        if (tidied > 0) log("Fixed small slips in $tidied scene(s) without AI.")
        if (ContentGate.dropRepeats(p) + tidied + oneTopic(p) > 0) store.save(p)
        var gate = ContentGate.check(p, p.writer, BUILT_IN)
        // Self-repair: the AI fixes what the check found (up to twice) before anything is given up.
        var round = 0
        while (gate.isNotEmpty() && p.writer != BUILT_IN && round < 2 && !cancelled()) {
            round++
            step("Fixing the script before making the video", null)
            gate.forEach { log("To fix: $it") }
            if (!fixScript(p, gate + ContentGate.advice(p))) break
            store.save(p)
            gate = ContentGate.check(p, p.writer, BUILT_IN)
            if (gate.isEmpty()) log("Script fixed and checked; making the video.")
        }
        if (round > 0 && oneTopic(p) > 0) { store.save(p); gate = ContentGate.check(p, p.writer, BUILT_IN) }
        if (gate.isNotEmpty() && p.writer != BUILT_IN && !cancelled()) {
            val dropped = ContentGate.dropUnsourced(p)
            if (dropped > 0) {
                log("Took out $dropped scene(s) with numbers no source confirms.")
                store.save(p)
                gate = ContentGate.check(p, p.writer, BUILT_IN)
            }
        }
        if (gate.isNotEmpty()) {
            gate.forEach { log("Not ready: $it") }
            if (Gemini.keyOnFreeTier == true) log(Gemini.BILLING_HELP)
            throw IllegalStateException("Not made, to protect your channel: ${gate.first()}${if (gate.size > 1) " (+${gate.size - 1} more, see the log)" else ""} Tap Rewrite to let the AI fix it.")
        }
        val dir = p.dir(store.root)
        dir.mkdirs()
        // Old voice and photo files from an earlier render.
        dir.listFiles()?.filter { it.name.startsWith("voice.") || it.name.startsWith("photo_") || it.name.startsWith("cutout_") }?.forEach { it.delete() }

        // Phase 1 (online, everything at once): voice, pictures, clips, logos and animated emoji all
        // download in parallel, with a time limit. Phase 2 (offline): planning and rendering need no internet.
        val gatherStart = System.currentTimeMillis()
        step("Getting the voice, pictures, clips and logos", null)
        // Scene lengths estimated from the words (the voice is recorded at the same time).
        val est = p.scenes.map { sc -> sc.say.split(Regex("\\s+")).count { it.isNotBlank() } / Prompts.wordsPerSecond(p.language) + ScenePainter.TRANSITION + 0.3 }
        // Pictures and logos, matched to the script. Free sources first need no key at all.
        val finder = MediaFinder(File(context.cacheDir, "media"), settings.pexelsKey, log, pixabayKey = settings.pixabayKey, pollinationsKey = settings.pollinationsKey)
        val found = java.util.concurrent.ConcurrentHashMap<Int, SceneMedia.Lazy>()
        val logos = LinkedHashMap<Int, Logo>()
        val credits = java.util.Collections.synchronizedList(ArrayList<String>())
        // Brand names the script forgot to mark still get their logo (checked against the official site).
        val autoBrands = BrandSpotter.mark(p.scenes, p.topic + " " + p.title)
        if (autoBrands > 0) { log("Found $autoBrands brand name(s) in the script without a logo; adding them."); store.save(p) }
        val photoScenes = p.scenes.withIndex().filter { it.value.type == "photo" }
        // The main subject of the video, for scenes that need a picture but have no search of their own.
        val topicQuery = (ContentGate.topicWords(p.topic) + ContentGate.topicWords(p.title)).distinct().filterNot { Bangla.has(it) }.take(3).joinToString(" ")
            // 3.58: a Bangla topic searches with the English words the script itself gave for its pictures.
            .ifBlank { if (Bangla.has(p.topic + p.title)) banglaTopicQuery(p) else "" }
        val brandScenes = p.scenes.withIndex().filter { it.value.type == "logo" || it.value.brand.isNotBlank() || it.value.brands.isNotEmpty() }
        val extraLogos = java.util.concurrent.ConcurrentHashMap<Int, MutableList<Logo>>()
        // Text scenes get a relevant picture or clip behind the words (darkened so the text stays readable).
        // 3.27: the hook gets a picture too (15-20 relevant pictures a video).
        val backdropScenes = if (settings.backdrops) p.scenes.withIndex().filter { (it.index > 0 || it.value.type == "hook") && ScenePainter.wantsBackdrop(it.value.type) } else emptyList()
        val clips = java.util.concurrent.atomic.AtomicInteger()
        val pictures = java.util.concurrent.atomic.AtomicInteger()
        val backdrops = java.util.concurrent.atomic.AtomicInteger()
        val stock = settings.pexelsKey.isNotBlank() || settings.pixabayKey.isNotBlank()
        // 3D split screen: decided before the downloads (3.22), so the bottom half's real 3D clips download with the rest.
        val split3d = when (settings.split3dMode) { "always" -> true; "off" -> false; else -> Math.floorMod(p.style + p.id.hashCode(), 2) == 0 }
        val stageFound = java.util.concurrent.ConcurrentHashMap<Int, SceneMedia.Lazy>()
        // Every picture and clip is looked at by Gemini before use: unrelated ones are thrown away.
        // 3.27: free Gemini keys look first, the paid key only when none of them can.
        val vision = if ((settings.geminiKey.isNotBlank() || settings.geminiFreeKeys.isNotEmpty()) && settings.checkPictures) VisionCheck(settings.geminiKey, log, settings.geminiFreeKeys) else null
        val rejected = java.util.concurrent.atomic.AtomicInteger()
        fun fits(f: File, query: String, line: String): Boolean {
            val ok = vision?.fits(f, query, line) != false
            if (!ok) { rejected.incrementAndGet(); log("Picture rejected (does not show \"${query.take(40)}\").") }
            return ok
        }
        /** The best matching photo that also passes the picture check (up to 3 candidates). */
        fun checkedPhoto(query: String, wiki: String, f: File, library: String, line: String): com.videostudio.app.ai.Found? {
            repeat(3) {
                val hit = runCatching { finder.photo(query, wiki, f, library) }.getOrNull() ?: return null
                if (fits(f, query.ifBlank { wiki }, line)) return hit
                f.delete()
            }
            return null
        }
        // Everything downloads at the same time (8 at once since 3.30) instead of one after another.
        val pool = java.util.concurrent.Executors.newFixedThreadPool(8)
        val jobs = ArrayList<java.util.concurrent.Future<*>>()
        fun clipFor(i: Int, query: String, seconds: Double, line: String = ""): Boolean {
            val clip = File(dir, "photo_$i.mp4")
            val credit = runCatching { Stock.pexelsVideo(settings.pexelsKey, query, clip, seconds) }.getOrNull()
                ?: runCatching { finder.pixabayVideo(query, clip, seconds) }.getOrNull() ?: return false
            // Decode the clip now, in parallel with the other downloads, never during rendering.
            val frameDir = File(dir, "clip_frames_$i")
            if (RenderGate.with(RenderGate.decode) { SceneMedia.Clip.prepare(clip, seconds, frameDir) } == 0) return false
            // The picture check looks at a frame from the middle of the clip.
            val mid = frameDir.listFiles { x -> x.name.endsWith(".jpg") }?.sortedBy { it.name }?.let { it.getOrNull(it.size / 2) }
            if (mid != null && !fits(mid, query, line)) { frameDir.deleteRecursively(); return false }
            credits.add(credit)
            found[i] = SceneMedia.Lazy { SceneMedia.Clip.loadFrames(frameDir) }
            return true
        }
        // 3.30 (owner: "15-20 relevant pictures in every video, not 0-2"): every scene in the picture half fills all
        // its picture slots (one per ~1.9 s, the slideshow pace). Each scene walks a ladder of relevant subjects until
        // its slots are full: its own search, its Wikipedia article (the article's 10-30 photos, no key needed), the
        // companies it names, then the video's main topic and its article. Every candidate still passes the picture check.
        val sceneFiles = java.util.concurrent.ConcurrentHashMap<Int, MutableList<File>>()
        val topicWiki: String by lazy { runCatching { finder.findArticle(topicQuery.ifBlank { p.topic }) }.getOrDefault("") }
        fun slots(i: Int) = Math.round(est[i] / SceneMedia.Slideshow.EVERY).toInt().coerceIn(1, 4)
        fun timeLeft() = System.currentTimeMillis() < gatherStart + GATHER_LIMIT_MS - 3_000
        fun fill(i: Int, scene: com.videostudio.app.data.Scene, own: String) {
            val files = sceneFiles.getOrPut(i) { java.util.Collections.synchronizedList(ArrayList()) }
            val brandNames = (listOf(scene.brand) + scene.brands.map { it.substringBefore('|') }).map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val ladder = ArrayList<Pair<String, String>>()
            if (own.isNotBlank()) ladder += own to scene.wiki
            if (scene.wiki.isNotBlank()) ladder += "" to scene.wiki
            for (b in brandNames) ladder += "" to b
            // The main topic only when Gemini can look at the picture (so it is checked against what the scene says).
            when { vision != null && topicQuery.isNotBlank() -> topicQuery; else -> null }?.let { ladder += it to ""; ladder += "" to "@topic" }
            var k = 0
            for ((q, w0) in ladder.distinct()) {
                val w = if (w0 == "@topic") topicWiki else w0
                if (q.isBlank() && w.isBlank()) continue
                while (files.size < slots(i) && timeLeft() && !cancelled()) {
                    val g = File(dir, if (k == 0) "photo_$i.jpg" else "photo_${i}_$k.jpg")
                    val hit = checkedPhoto(q, w, g, scene.library.takeIf { q == own }.orEmpty(), scene.say) ?: break
                    credits.add(hit.credit); files.add(g); k++
                    if (scene.type == "photo") pictures.incrementAndGet() else backdrops.incrementAndGet()
                }
                if (files.size >= slots(i)) return
            }
            // Last rung: a scene about an idea (no named person, company or product) gets a made-to-measure
            // illustration of its own search, checked like any picture, when a free Pollinations key is set.
            val idea = own.ifBlank { scene.text }.trim()
            if (brandNames.isEmpty() && scene.wiki.isBlank() && idea.isNotBlank() && !MediaFinder.isAbstract(idea)) {
                while (files.size < slots(i) && timeLeft() && !cancelled()) {
                    val g = File(dir, "photo_${i}_ai$k.jpg")
                    val hit = runCatching { finder.illustration("$idea ($topicQuery)", g) }.getOrNull() ?: break
                    if (!fits(g, idea, scene.say)) { g.delete(); break }
                    credits.add(hit.credit); files.add(g); k++
                    if (scene.type == "photo") pictures.incrementAndGet() else backdrops.incrementAndGet()
                }
            }
        }
        for ((i, scene) in photoScenes) jobs += pool.submit {
            if (cancelled()) return@submit
            val query = scene.query.ifBlank { if (Bangla.has(scene.text)) Bangla.hints(scene.say + " " + scene.text).take(3).joinToString(" ").ifBlank { topicQuery } else scene.text }
            if (stock && scene.library.isBlank() && clipFor(i, query, est[i], scene.say)) { clips.incrementAndGet(); return@submit }
            fill(i, scene, query)
        }
        // Quote scenes: the speaker's photo from Wikipedia.
        for ((i, scene) in p.scenes.withIndex().filter { it.value.type == "quote" && it.value.wiki.isNotBlank() }) jobs += pool.submit {
            val f = File(dir, "photo_$i.jpg")
            runCatching { finder.photo("", scene.wiki, f) }.getOrNull()?.let { hit ->
                credits.add(hit.credit)
                found[i] = SceneMedia.Lazy { loadBitmap(f)?.let { SceneMedia.Photo(it) } }
            }
        }
        for ((i, scene) in backdropScenes) jobs += pool.submit {
            if (cancelled()) return@submit
            // Only the script's own filmable search; never words guessed from a spoken line (that gave guitars
            // and sarcophagi behind "the part most people miss"). Abstract searches fall to the scene's named
            // subjects and the video's main topic, still checked against what the scene says.
            val own = scene.query.trim().let { own -> if (own.isNotBlank() && !MediaFinder.isAbstract(own)) own else "" }
            if (own.isBlank() && vision == null && scene.wiki.isBlank() && scene.brand.isBlank()) return@submit
            if (stock && own.isNotBlank() && clipFor(i, own, est[i], scene.say)) { backdrops.incrementAndGet(); return@submit }
            fill(i, scene, own)
        }
        // Logos in one task (the logo check keeps state between steps), alongside the pictures.
        jobs += pool.submit {
            val logoCache = HashMap<String, Logo?>()
            for ((i, scene) in brandScenes) {
                if (cancelled()) return@submit
                val name = scene.brand.ifBlank { scene.text }
                // Gemini looks at every logo candidate. If it cannot answer (offline/quota), only the two strongest
                // sources pass: an exact Simple Icons match or a Wikidata logo confirmed by the official website.
                val verify: (Logo, File) -> Boolean = { l, f ->
                    when (vision?.isOfficialLogo(f, name, scene.domain)) {
                        true -> true
                        false -> false
                        // 3.48: with no picture check, a site icon from the official domain in our own list is trusted too.
                        null -> l is Logo.Vector || f.name.startsWith("wdlogo_") || BrandSpotter.trusted(name, scene.domain)
                    }
                }
                if (scene.brand.isNotBlank() || scene.type == "logo") {
                    val logo = logoCache.getOrPut(MediaFinder.key(name + scene.domain)) { runCatching { finder.logo(name, scene.domain, if (scene.type == "logo") scene.wiki else "", verify) }.getOrNull() }
                    if (logo != null) synchronized(logos) { logos[i] = logo }
                }
                // 3.27: every other company or tool the scene names gets its own checked logo too (none skipped).
                for (b in scene.brands) {
                    if (cancelled()) return@submit
                    val bn = b.substringBefore('|').trim(); val bd = b.substringAfter('|', "").trim()
                    if (bn.isBlank() || bn.equals(scene.brand, true)) continue
                    val check: (Logo, File) -> Boolean = { l, f ->
                        when (vision?.isOfficialLogo(f, bn, bd)) { true -> true; false -> false; null -> l is Logo.Vector || f.name.startsWith("wdlogo_") || BrandSpotter.trusted(bn, bd) }
                    }
                    val l = logoCache.getOrPut(MediaFinder.key(bn + bd)) { runCatching { finder.logo(bn, bd, "", check) }.getOrNull() } ?: continue
                    extraLogos.getOrPut(i) { java.util.Collections.synchronizedList(ArrayList()) }.add(l)
                }
            }
        }
        // 3.22, Zach D Films-style bottom half: a real, free 3D-rendered animation clip for each scene's subject
        // (Pixabay's animation category first, then Pexels), checked by Gemini against what the scene says. Submitted
        // last, so the top half's pictures always come first; a scene without a good clip keeps the built-in 3D.
        if (split3d && stock && settings.stageClips) {
            val plan = com.videostudio.app.render.Scene3D.planShots(p.scenes) { p.scenes[it].brand.isNotBlank() }
            for ((i, scene) in p.scenes.withIndex()) {
                val subject = com.videostudio.app.render.Scene3D.STAGE_SEARCH[plan[i]]
                    ?: scene.query.trim().takeIf { plan[i] == 10 && scene.type !in setOf("stat", "question", "hook") && it.isNotBlank() && !MediaFinder.isAbstract(it) }
                    ?: continue
                jobs += pool.submit {
                    if (cancelled()) return@submit
                    val f = File(dir, "stage_$i.mp4")
                    val seconds = est[i]
                    val credit = runCatching { finder.pixabayVideo(subject, f, seconds, animation = true) }.getOrNull()
                        ?: runCatching { Stock.pexelsVideo(settings.pexelsKey, "$subject 3d animation", f, seconds, orientation = "landscape", about = subject) }.getOrNull()
                        ?: return@submit
                    val frames = File(dir, "stage_frames_$i")
                    if (RenderGate.with(RenderGate.decode) { SceneMedia.Clip.prepare(f, seconds, frames, maxWidth = 960, maxHeight = 960) } == 0) return@submit
                    val mid = frames.listFiles { x -> x.name.endsWith(".jpg") }?.sortedBy { it.name }?.let { it.getOrNull(it.size / 2) }
                    if (mid != null && !fits(mid, "$subject (3D animation)", scene.say)) { frames.deleteRecursively(); return@submit }
                    credits.add(credit)
                    stageFound[i] = SceneMedia.Lazy { SceneMedia.Clip.loadFrames(frames) }
                }
            }
        }
        // Animated emoji too, in the same go.
        val animatedFound = java.util.concurrent.ConcurrentHashMap<String, com.airbnb.lottie.LottieComposition>()
        val emojis = (p.scenes.map { it.emoji.trim() } + "💬" + "💡").filter { it.isNotBlank() }.distinct()
        for (e in emojis) jobs += pool.submit { AnimatedEmoji.load(e, File(context.cacheDir, "emoji"))?.let { animatedFound[e] = it } }
        pool.shutdown()

        // Acronyms are spelled out for the voice (RLHF -> R-L-H-F); the captions keep the written words.
        val script = Speech.forVoice(p.scenes.joinToString(" ") { it.say.trim() })
        step("Recording the voice", null)
        // 3.35: a job cut off by Android keeps its voice (same script, same voice settings), so the render can go on
        // from its saved pieces instead of starting again.
        val voiceId = Voices.forVideo(p.voice, p.language)
        val bangla = Bangla.isOn(p)
        val voiceKey = sha1("$script|${if (bangla) "lively|$voiceId" else p.voice}|${settings.voiceRate}|${settings.expressiveVoice}|${settings.expressiveVoiceName}")
        val reused = savedVoice(dir, voiceKey)
        if (reused != null) log("Voice: using the one recorded before this job was cut off (${reused.voice}).")
        val expressive: VoiceResult? = reused ?: (if (bangla && settings.expressiveVoice) banglaGemini(script, dir) else null) ?: if (!bangla && settings.expressiveVoice && settings.geminiKey.isNotBlank()) runCatching {
            log("Voice: expressive Gemini voice (${settings.expressiveVoiceName})…")
            GeminiTts.speak(settings.geminiKey, script, settings.expressiveVoiceName, File(dir, "voice.wav"))
        }.onFailure { log("The expressive voice is not available right now (${it.message?.take(80)}); using the Microsoft voice.") }.getOrNull() else null
        // 3.21, owner's rule: only natural human voices in videos. Gemini's natural narrator first, then Microsoft's most
        // human voices (Multilingual neural first), each tried twice. The phone's built-in (robotic) voice is never used:
        // if no natural voice answers, the video is recorded again by itself in a few minutes.
        val voice: VoiceResult = expressive ?: run {
            var lastErr = ""
            for (attempt in 0..1) for (id in Voices.natural(voiceId)) {
                if (cancelled()) throw IllegalStateException("Stopped")
                try {
                    log("Voice: ${Voices.find(voiceId).label} (Microsoft natural voice ${id.removePrefix("en-US-")})…")
                    // 3.58: Bangla is recorded sentence by sentence, each with its own pace and tone (BanglaVoice).
                    fun record(rate: String) = if (bangla) BanglaVoice.speak(script, id, rate, File(dir, "voice.mp3")) else EdgeTts.speak(script, id, rate, File(dir, "voice.mp3"))
                    val first = record(settings.voiceRate)
                    // Fit the chosen length (60 s by default): re-record slightly slower or faster, at most 12%.
                    val fit = fitRate(settings.voiceRate, first.seconds)
                    return@run if (fit != null) {
                        log(String.format("Voice is %.0f s; re-recording at %s to land in 50-60 s.", first.seconds, fit))
                        runCatching { record(fit) }.getOrDefault(first)
                    } else first
                } catch (e: Exception) { lastErr = e.message?.take(80) ?: e.toString() }
                if (attempt == 1) Thread.sleep(3000)
            }
            if (bangla) banglaGemini(script, dir)?.let { return@run it }
            else if (settings.geminiKey.isNotBlank()) runCatching {
                log("Trying the natural Gemini voice once more…")
                return@run GeminiTts.speak(settings.geminiKey, script, settings.expressiveVoiceName, File(dir, "voice.wav"))
            }
            throw NoNaturalVoice("No natural voice could be reached right now ($lastErr). Video Studio never uses a robotic voice, so it will record this video again by itself in a few minutes.")
        }
        p.voiceUsed = voice.voice
        if (reused == null) saveVoice(dir, voiceKey, voice)
        File(dir, "words.json").writeText(
            JSONArray(voice.words.map { JSONObject().put("word", it.text).put("start", it.start).put("end", it.end) }).toString()
        )
        log(String.format("Voice: %.1f s, %d words.", voice.seconds, voice.words.size))
        if (cancelled()) return

        // Just under 50 s? Hold the ending (comment question on screen, music playing) for up to 4.5 s.
        val duration = if (voice.seconds < Prompts.MIN_SEC) minOf(Prompts.MIN_SEC + 0.5, voice.seconds + 4.5) else voice.seconds
        if (duration > voice.seconds + 0.1) log(String.format("Holding the ending %.1f s so the video reaches %.0f s.", duration - voice.seconds, duration))
        val timeline = Timeline(p.scenes, voice.words, duration)
        // 3.30: scene times for the subtitle tracks in other languages (made at upload time).
        runCatching { File(dir, "spans.json").writeText(com.videostudio.app.ai.Translate.writeSpans(timeline.spans.map { it.start to it.end })) }


        // Wait for the downloads, but never longer than the time limit: whatever is not here by then is
        // left out (the scene uses clean type or its photo), so a slow site never holds the video up.
        val deadline = gatherStart + GATHER_LIMIT_MS
        for (j in jobs) runCatching { j.get((deadline - System.currentTimeMillis()).coerceAtLeast(1), java.util.concurrent.TimeUnit.MILLISECONDS) }
        pool.shutdownNow()
        // 3.30: each scene's pictures become one slideshow (a picture still downloading at the time limit is left out).
        for ((i, list) in sceneFiles) {
            if (found.containsKey(i)) continue
            val files = synchronized(list) { list.filter { it.exists() && it.length() > 0 } }
            if (files.isEmpty()) continue
            found[i] = SceneMedia.Lazy {
                val bmps = files.mapNotNull { loadBitmap(it) }
                when { bmps.size > 1 -> SceneMedia.Slideshow(bmps); bmps.size == 1 -> SceneMedia.Photo(bmps[0]); else -> null }
            }
        }
        log(String.format("Downloads done in %d s. Everything from here works offline.", (System.currentTimeMillis() - gatherStart) / 1000))
        if (cancelled()) return
        val media = LinkedHashMap<Int, SceneMedia.Lazy>().apply { found.keys.sorted().forEach { put(it, found.getValue(it)) } }
        // Frozen copies: a download that finishes after the time limit can no longer change what the render uses.
        val logosFinal: Map<Int, Logo> = synchronized(logos) { LinkedHashMap(logos) }
        if (credits.isNotEmpty()) File(dir, "credits.txt").writeText(synchronized(credits) { credits.joinToString("\n") })
        if (photoScenes.isNotEmpty()) log("Pictures: ${clips.get()} video clip(s), ${pictures.get()} photo(s) for ${photoScenes.size} photo scene(s).")
        if (backdropScenes.isNotEmpty()) log("Backgrounds: ${backdrops.get()} of ${backdropScenes.size} talking scenes got a matching picture or clip.")
        if (vision != null) log("Picture check: ${rejected.get()} unrelated picture(s) or clip(s) thrown away.")
        log("Pictures and clips in this video: ${pictures.get() + backdrops.get() + clips.get()} in ${found.size} scene(s) (aim: 15-20).")
        val extraFinal: Map<Int, List<Logo>> = extraLogos.mapValues { it.value.toList() }
        if (brandScenes.isNotEmpty()) log("Logos: ${logosFinal.size + extraFinal.values.sumOf { it.size }} logo(s) for ${p.scenes.sumOf { (if (it.brand.isNotBlank()) 1 else 0) + it.brands.size }} named companies and tools.")

        // A look of its own for every video (captions, transitions, background), different from the last one.
        if (p.style < 0) {
            val history = settings.styleHistory.ifEmpty { listOfNotNull(settings.lastStyle.takeIf { it >= 0 }) }
            p.style = Look.pickFresh(p.id.hashCode(), history, settings.lookMode)
            settings.lastStyle = p.style
            settings.styleHistory = listOf(p.style) + history
            store.save(p)
        }
        val look = Look.of(p.style)
        // Colour palette: Auto picks the least recently used one, so the colours change every video too.
        if (p.palette == Palettes.AUTO || p.palette.isBlank()) {
            p.palette = Palettes.pickFresh(p.id.hashCode() / 3, settings.paletteHistory)
            settings.paletteHistory = listOf(p.palette) + settings.paletteHistory
            store.save(p)
        }
        log("Style: ${look.description}${if (p.mood.isNotBlank()) ", ${p.mood} music" else ""}.")

        // Emphasis words: when each is spoken (zoom punch, coloured caption, hit sound).
        val emphasisTimes = p.scenes.withIndex().mapNotNull { (i, sc) ->
            val k = MediaFinder.key(sc.emphasis)
            if (k.isEmpty()) null else timeline.words.firstOrNull { it.scene == i && MediaFinder.key(it.text) == k }?.start
                // "ব্যাটারি" is spoken as "ব্যাটারির": the word with its ending counts too.
                ?: if (Bangla.has(k)) timeline.words.firstOrNull { it.scene == i && MediaFinder.key(it.text).startsWith(k) }?.start else null
        }
        // Sound design cues from the scenes.
        val pops = ArrayList<Double>()
        val hits = ArrayList<Double>(emphasisTimes)
        p.scenes.forEachIndexed { i, sc ->
            val span = timeline.spans[i]
            when (sc.type) {
                "list", "steps", "chart", "timeline", "tier" -> {
                    val n = when (sc.type) { "chart" -> sc.items.take(5).size; "tier" -> sc.items.take(6).size; else -> sc.items.take(4).size }
                    ScenePainter.itemDelays(n, span.end - span.start).forEach { pops.add(span.start + it + 0.05) }
                }
                "logo", "quote" -> pops.add(span.start + 0.12)
                "stat" -> if (emphasisTimes.none { it in span.start..span.end }) hits.add(span.start + 0.15)
            }
        }
        // Liquid glass look: a tactile click on every UI micro-event (cursor taps, toggle, notification).
        if (look.glass) p.scenes.forEachIndexed { i, sc ->
            val span = timeline.spans[i]
            val d = span.end - span.start
            when (sc.type) {
                "hook" -> pops.add(span.start + ScenePainter.HOOK_CLICK)
                "compare" -> pops.add(span.start + (d * 0.42).coerceIn(0.5, 2.2))
                "outro" -> { pops.add(span.start + ScenePainter.OUTRO_BANNER + 0.1); pops.add(span.start + ScenePainter.OUTRO_CLICK) }
            }
        }
        // Hook intro: an impact boom right at the start (a sharp sound in the first second stops the scroll).
        hits.add(0, 0.03)
        if (timeline.spans.size > 1) pops.add(timeline.spans[1].start - 0.05)
                val risers = if (timeline.spans.size >= 3) listOf(timeline.spans.last().start) else emptyList()
        // Richer sound design: clicks, paper, a bass drop on the payoff, a heartbeat under the hook.
        val clicks = ArrayList<Double>()
        val papers = ArrayList<Double>()
        p.scenes.forEachIndexed { i, sc ->
            val span = timeline.spans[i]
            when (sc.type) {
                "document" -> { papers.add(span.start + 0.05); clicks.add(span.start + 0.6) }
                "map" -> clicks.add(span.start + ScenePainter.MAP_PIN)
            }
            if (look.paper && i > 0) papers.add(span.start)
        }
        val drops = risers.toList()
        val pulses = if (p.mood in setOf("dramatic", "energetic", "")) listOf(0.6, 1.4).filter { it < (timeline.spans.firstOrNull()?.end ?: 0.0) } else emptyList()

        // Animated emoji (Noto, free): the fire flickers, the bulb glows.
        val animated = HashMap(animatedFound)
        if (animated.isNotEmpty()) credits.add(AnimatedEmoji.CREDIT)
        // Pop-out photos: cut the subject out on the phone, so the headline can sit behind it.
        val cutouts = HashMap<Int, Cutout>()
        for ((i, scene) in p.scenes.withIndex()) {
            if (scene.type != "photo" || scene.text.isBlank() || cutouts.size >= 3) continue
            val f = File(dir, "photo_$i.jpg")
            if (!f.exists()) continue
            val out = File(dir, "cutout_$i.png")
            if (Segmenter.cut(context, f, out)) Cutout.load(out)?.let { cutouts[i] = it }
        }
        if (credits.isNotEmpty()) File(dir, "credits.txt").writeText(synchronized(credits) { credits.joinToString("\n") })
        log("Motion: ${animated.size} animated emoji, ${cutouts.size} pop-out photo(s).")

        val motion = MotionPlan(p.id.hashCode(), p.scenes.map { it.type.lowercase(Locale.ROOT) }, look, settings.motionHistory)
        settings.motionHistory = listOf(motion.signature) + settings.motionHistory
        log("Motion plan: ${motion.describe()}")
        // 3D split screen: every other video by default (stable per project, so a re-render keeps its layout).
        val stage: Map<Int, SceneMedia.Lazy> = HashMap(stageFound)
        // 3.24: a different 3D look for every scene (material, camera, stage, entrance), never one of the last 240 used.
        // 3.25: each look fits its moment (hook bold, numbers clean, good news warm, bad news noir, AI hologram...).
        val stageLooks = com.videostudio.app.render.StageLooks.plan(p.scenes, p.id.hashCode().toLong() * 31 + p.style, settings.stageHistory)
        if (split3d) {
            settings.stageHistory = stageLooks.map { it.key } + settings.stageHistory
            log("3D looks: " + stageLooks.take(4).joinToString("; ") + if (stageLooks.size > 4) "; …" else "")
        }
        if (split3d) log("Layout: 3D split screen (pictures and motion graphics on top, 3D animation below)." +
            if (stage.isNotEmpty()) " Real 3D animation clips for ${stage.size} scene(s); the built-in cinematic 3D for the rest." else "")
        fun newPainter() = ScenePainter(
            context, p.scenes, timeline, Palettes.find(p.palette), settings.seriesName, media, logosFinal, look, emphasisTimes,
            animated, cutouts, stutter12 = settings.stutter12, motionPlan = motion, split3d = split3d, stage = stage, stageLooks = stageLooks, extraLogos = extraFinal,
            skillFx = settings.skillFx,
        )
        var painter = newPainter()
        val (w, h) = if (settings.quality == "720") 720 to 1280 else 1080 to 1920
        val fps = if (settings.smooth60) 60 else 30
        val renderer = VideoRenderer(w, h, fps)
        val audioPlan = AudioMix.Plan(
            durationSec = timeline.duration,
            sceneStarts = timeline.spans.map { it.start },
            music = settings.music,
            sfx = settings.soundEffects,
            seed = p.id.hashCode(),
            mood = p.mood,
            pops = pops,
            hits = hits,
            risers = risers,
            clicks = clicks,
            papers = papers,
            drops = drops,
            pulses = pulses,
        )
        // 3.36: the same music and sound effects go under each language's dubbed voice later.
        runCatching { File(dir, "audioplan.json").writeText(AudioMix.toJson(audioPlan)) }
        // 3.35: finished pieces of this exact video (same voice, timing, size and app version) are kept on disk, so a
        // render cut off by Android goes on from where it stopped. Pieces of an older version of the video are removed.
        val pieceKey = sha1("$voiceKey|${timeline.spans.joinToString(",") { "%.3f".format(it.start) }}|$w|$h|$fps|${com.videostudio.app.BuildConfig.VERSION_CODE}|${p.scenes.joinToString("|") { it.say + it.type + it.query }}").take(16)
        val piecesRoot = File(dir, "render_pieces")
        piecesRoot.listFiles()?.filter { it.name != pieceKey }?.forEach { it.deleteRecursively() }
        val pieces = File(piecesRoot, pieceKey)
        if ((pieces.list()?.count { it.endsWith(".ok") } ?: 0) > 0) log("Going on from the finished part of the render (kept when the job was cut off).")
        step("Getting ready to render", null)
        log(String.format("Rendering ${w}x$h at $fps fps, %.1f s…", timeline.duration))
        val started = System.currentTimeMillis()
        try {
            // One render at a time on the phone: it is much faster than several sharing it.
            if (!RenderGate.acquire(RenderGate.render, cancelled) { step("Waiting for the video before it to finish rendering", null); log("Another video is rendering; this one starts right after it.") }) return
            try {
                // Fastest first: the graphics chip (Android 10+), then the CPU with two threads, then one
                // thread. Every mode makes the same video; a problem in one moves to the next.
                if (settings.gpuAttempt) {
                    // The last GPU render never finished (the app was closed by it): this phone renders on the CPU from now on.
                    settings.gpuAttempt = false
                    settings.gpuRender = false
                    log("The graphics-chip render did not finish last time, so this phone now renders on the CPU (Settings can switch it back).")
                }
                val modes = (if (android.os.Build.VERSION.SDK_INT >= 29 && settings.gpuRender) listOf(RenderMode.GPU) else emptyList()) +
                    listOf(RenderMode.PARALLEL, RenderMode.ONE_THREAD)
                for ((n, mode) in modes.withIndex()) {
                    val name = when (mode) { RenderMode.GPU -> "graphics chip"; RenderMode.PARALLEL -> "CPU cores"; RenderMode.ONE_THREAD -> "safe mode" }
                    // Several painters draw at once, one per CPU core, as many as the phone's memory allows.
                    val helpers = if (mode == RenderMode.PARALLEL) List(parallelWorkers() - 1) { newPainter() } else emptyList()
                    val label = "Rendering the video ($name${if (helpers.isNotEmpty()) " x${helpers.size + 1}" else ""})"
                    step(label, 0f)
                    val t0 = System.currentTimeMillis()
                    if (mode == RenderMode.GPU) settings.gpuAttempt = true
                    try {
                        renderer.render(painter, timeline.duration, voice.audio, audioPlan, p.video(store.root), cancelled, mode, helpers,
                            checkpoint = pieces, cuts = timeline.spans.map { it.start }) { f ->
                            // Live speed and time left, so a long render never looks stuck.
                            val secs = (System.currentTimeMillis() - t0) / 1000.0
                            val left = if (f > 0.03f) (secs / f * (1 - f)).toInt() else -1
                            step(if (left >= 0) "$label · about ${if (left >= 60) "${left / 60} min ${left % 60} s" else "$left s"} left" else label, f)
                        }
                        settings.gpuAttempt = false
                        log(String.format("Rendered on the %s in %d s.", name, (System.currentTimeMillis() - t0) / 1000))
                        break
                    } catch (e: Throwable) {
                        settings.gpuAttempt = false
                        if (cancelled() || n == modes.lastIndex) throw e
                        log("Render problem on the $name (${(e.message ?: e.javaClass.simpleName).take(90)}); trying again a safer way…")
                        runCatching { painter.release() }
                        System.gc()
                        painter = newPainter()
                    } finally {
                        helpers.forEach { runCatching { it.release() } }
                    }
                }
            } finally {
                RenderGate.render.release()
            }
            val first = timeline.spans.first()
            renderer.thumbnail(painter, minOf(first.start + 1.2, (first.end - 0.2).coerceAtLeast(0.5)), p.thumb(store.root))
        } finally {
            painter.release()
        }
        piecesRoot.deleteRecursively() // the video is whole: its pieces are no longer needed
        p.durationSec = timeline.duration
        p.status = if (p.uploads.isNotEmpty()) Status.POSTED else Status.RENDERED
        p.error = ""
        store.save(p)
        val total = (System.currentTimeMillis() - makeStart) / 1000
        log(String.format("Video ready: rendering took %d s; whole video %d min %02d s.", (System.currentTimeMillis() - started) / 1000, total / 60, total % 60))
    }

    private fun sha1(s: String): String =
        java.security.MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** 3.35: the voice recorded for this exact script and voice settings, if it is still on disk. */
    private fun savedVoice(dir: File, key: String): VoiceResult? = runCatching {
        val o = JSONObject(File(dir, "voice_saved.json").readText())
        if (o.getString("key") != key) return null
        val audio = File(dir, o.getString("file"))
        if (!audio.exists() || audio.length() < 1000) return null
        val a = o.getJSONArray("words")
        val words = (0 until a.length()).map { a.getJSONObject(it) }.map { Word(it.getString("t"), it.getDouble("s"), it.getDouble("e")) }
        VoiceResult(audio, words, o.getDouble("seconds"), o.getString("voice"))
    }.getOrNull()

    private fun saveVoice(dir: File, key: String, v: VoiceResult) = runCatching {
        val a = JSONArray(v.words.map { JSONObject().put("t", it.text).put("s", it.start).put("e", it.end) })
        File(dir, "voice_saved.json").writeText(JSONObject().put("key", key).put("file", v.audio.name).put("seconds", v.seconds)
            .put("voice", v.voice).put("words", a).toString())
    }

    /** How many painters draw at once on the CPU: one per two cores, up to 4, limited by the memory Android gives the app. */
    private fun parallelWorkers(): Int {
        val cores = Runtime.getRuntime().availableProcessors()
        val heapMb = Runtime.getRuntime().maxMemory() / (1024 * 1024)
        return when {
            heapMb >= 380 -> (cores / 2).coerceIn(2, 4)
            heapMb >= 250 -> 2
            else -> 1
        }
    }

    /** Pictures are brought down to just cover the 1080x1920 frame, so a render never runs out of memory. */
    private fun loadBitmap(f: File): Bitmap? = MediaLoad.fit(f)

    /**
     * 3.30 (multi-language): the title, description and spoken lines in the chosen languages, one AI call, saved with
     * the project so a retry never asks again. Empty when it is off or no AI answers (the upload goes on in English).
     */
    private fun translations(p: Project): Map<String, com.videostudio.app.ai.Translate.Version> {
        val languages = com.videostudio.app.ai.Translate.forVideo(p.language, settings.languages)
        if (!settings.multiLanguage || languages.isEmpty()) return emptyMap()
        val file = File(p.dir(store.root), "translations.json")
        val title = p.ytTitle.ifBlank { p.displayTitle() }
        val lines = p.scenes.map { it.say }
        runCatching { if (file.exists()) return com.videostudio.app.ai.Translate.parse(file.readText(), languages, lines.size).takeIf { it.isNotEmpty() } ?: throw IllegalStateException() }
        step("Translating title and subtitles", null)
        val description = publishText(p, settings, forYouTube = true, credits = emptyList())
        val out = com.videostudio.app.ai.Translate.run(settings.geminiFreeKeys, settings.geminiKey, title, description, lines, languages, log)
        if (out.isEmpty()) { log("Translations are not available right now; posting in ${if (Bangla.isOn(p)) "Bangla" else "English"} only."); return out }
        runCatching {
            file.writeText(org.json.JSONObject().apply {
                out.forEach { (k, v) -> put(k, org.json.JSONObject().put("title", v.title).put("description", v.description).put("lines", JSONArray(v.lines))) }
            }.toString())
        }
        log("Title and description in ${out.size} more language(s): ${out.keys.joinToString(", ")}.")
        return out
    }

    /**
     * 3.36 (owner: "these videos should be available in 5 languages... in every social platform"): the video's voice in
     * Hindi, Bangla, Spanish, French and Portuguese, each a finished soundtrack (natural voice + the same music and
     * sound effects) the length of the video, saved as dub_<code>.m4a next to it. Natural voices only (Gemini's when
     * the owner uses it, Microsoft's neural voices next, never the phone's); a language that fails is simply tried
     * again next time. Never fails the job. Returns the languages that have a dub.
     */
    fun makeDubs(p: Project): List<String> {
        if (!settings.multiLanguage || !settings.dubVoices) return emptyList()
        val dir = p.dir(store.root)
        val plan = runCatching { AudioMix.fromJson(File(dir, "audioplan.json").readText()) }.getOrNull()
        if (plan == null || !p.video(store.root).exists()) { log("Voice languages: render the video again to add them."); return emptyList() }
        val localized = translations(p)
        val done = ArrayList<String>()
        val female = Voices.find(p.voice).label.contains("female")
        val renderer = VideoRenderer(16, 16)
        for (code in com.videostudio.app.ai.Translate.five(p.language)) {
            if (cancelled()) break
            val out = File(dir, "dub_$code.m4a")
            val lines = localized[code]?.lines.orEmpty()
            val key = sha1(lines.joinToString("|") + "|" + p.voice + "|" + plan.durationSec)
            val keyFile = File(dir, "dub_$code.key")
            if (out.exists() && runCatching { keyFile.readText() }.getOrNull() == key) { done += code; continue }
            if (lines.isEmpty()) continue
            val name = com.videostudio.app.ai.Translate.nameOf(code)
            step("Voice in $name", null)
            val text = Speech.forVoice(lines.joinToString(" ") { it.trim() })
            val result = runCatching { dubVoice(code, text, female, plan.durationSec, File(dir, "dub_voice_$code")) }
                .onFailure { log("Voice in $name: not available right now (${it.message?.take(70)}); tried again next time.") }.getOrNull() ?: continue
            runCatching {
                RenderGate.with(RenderGate.decode) { renderer.writeSoundtrack(result.audio, plan, out) }
                keyFile.writeText(key)
                done += code
                log(String.format("Voice in %s: %.0f s (%s).", name, result.seconds, result.voice))
            }.onFailure { log("Voice in $name: ${it.message?.take(80)}") }
            result.audio.delete()
        }
        if (done.isNotEmpty()) log("Voice languages ready: ${done.joinToString { com.videostudio.app.ai.Translate.nameOf(it) }}.")
        return done
    }

    /** 3.58: the language the video itself speaks, for YouTube (anything but Bangla stays "en", as before). */
    private fun original(p: Project) = if (Bangla.isOn(p)) Bangla.CODE else "en"

    /** English picture words for a video with a Bangla topic: the search or article its scenes name most. */
    private fun banglaTopicQuery(p: Project): String =
        (p.scenes.map { it.wiki.trim() }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: p.scenes.firstOrNull { it.query.isNotBlank() }?.query ?: Bangla.hints(p.topic + " " + p.title).take(3).joinToString(" ")).take(60)

    /**
     * 3.58: Gemini's voice in Bangla (independent tests put it among the two most human Bangla voices): the free keys first, the paid one last. A take
     * that is far too short or too long for its words (a known slip with Bangla) is thrown away.
     */
    private fun banglaGemini(script: String, dir: File): VoiceResult? {
        val keys = (settings.geminiFreeKeys + settings.geminiKey).filter { it.isNotBlank() }.distinct()
        for (k in keys) {
            if (cancelled()) return null
            val r = runCatching {
                log("Voice: expressive Gemini voice in Bangla (${settings.expressiveVoiceName})…")
                GeminiTts.speak(k, script, settings.expressiveVoiceName, File(dir, "voice.wav"))
            }.onFailure { log("The Gemini voice is not available right now (${it.message?.take(80)}).") }.getOrNull() ?: continue
            val words = script.split(Regex("\\s+")).count { it.isNotBlank() }
            if (r.seconds > 0 && words / r.seconds in 1.7..3.6) return r
            log(String.format("The Gemini voice read %d words in %.0f s, which is not right; using another voice.", words, r.seconds))
            return null
        }
        return null
    }

    /** One language's voice, fitted to the video: Gemini's natural voice first (free keys, then paid), Microsoft's next. */
    private fun dubVoice(code: String, text: String, female: Boolean, videoSec: Double, base: File): VoiceResult {
        if (settings.expressiveVoice) {
            val keys = settings.geminiFreeKeys + listOfNotNull(settings.geminiKey.takeIf { it.isNotBlank() })
            for (k in keys) {
                val r = runCatching { GeminiTts.speak(k, text, settings.expressiveVoiceName, File(base.path + ".wav")) }.getOrNull() ?: continue
                if (r.seconds <= videoSec + 0.5) return r
                break // too long for the video: Microsoft's voice can speak faster
            }
        }
        var last: Exception? = null
        for (id in com.videostudio.app.ai.Translate.dubVoices(code, female)) {
            try {
                val f = File(base.path + ".mp3")
                val first = EdgeTts.speak(text, id, settings.voiceRate, f, needWords = false)
                val rate = com.videostudio.app.ai.Translate.dubRate(settings.voiceRate, first.seconds, videoSec) ?: return first
                return runCatching { EdgeTts.speak(text, id, rate, f, needWords = false) }.getOrDefault(first)
            } catch (e: Exception) { last = e }
        }
        throw last ?: IllegalStateException("no voice for $code")
    }

    /**
     * 3.36: YouTube videos posted through Buffer (or anywhere but the direct upload) get the same languages: the
     * video is found on the owner's channel by its title, then the translated titles, descriptions and the five
     * subtitle tracks are added to it. Needs the direct YouTube sign-in (Settings); done once per video.
     */
    fun addLanguagesToYouTube(p: Project, waitMs: Long = 0): String? {
        if (!settings.multiLanguage) return null
        val dir = p.dir(store.root)
        val mark = File(dir, "yt_languages.txt")
        if (mark.exists()) return null
        val yt = YouTube(settings)
        if (yt.configProblem() != null || !yt.signedIn) return "YouTube languages: sign in to YouTube once (Settings) so videos posted through Buffer get the 5 languages too."
        val title = p.ytTitle.ifBlank { p.displayTitle() }
        val direct = p.uploads.lastOrNull { it.platform == "youtube" && ("watch?v=" in it.url || "youtu.be/" in it.url || "/shorts/" in it.url) }?.url
        val until = System.currentTimeMillis() + waitMs
        var id = direct?.let { YouTube.idFromUrl(it) }
        while (id == null) {
            id = runCatching { yt.findUpload(title) }.getOrNull()
            if (id != null || System.currentTimeMillis() >= until || cancelled()) break
            Thread.sleep(30_000)
        }
        if (id == null) return "YouTube languages: the video is not on the channel yet; added by itself later."
        val localized = translations(p)
        if (localized.isEmpty()) return "YouTube languages: translations not available right now; tried again later."
        val err = yt.setLocalizations(id, localized.mapValues { it.value.title to it.value.description }, language = original(p))
        if (err != null) return "YouTube languages: $err"
        addSubtitles(p, id, localized)
        mark.writeText(id)
        val line = "YouTube: title, description and subtitles in ${localized.size} more languages (${localized.keys.take(5).joinToString { com.videostudio.app.ai.Translate.nameOf(it) }}…)."
        log(line)
        return line
    }

    /** 3.30: subtitle tracks viewers can pick (English + the first few languages). A failure never fails the upload. */
    private fun addSubtitles(p: Project, videoId: String, localized: Map<String, com.videostudio.app.ai.Translate.Version>) {
        if (!settings.multiLanguage || settings.subtitleTracks <= 0) return
        val spans = runCatching { com.videostudio.app.ai.Translate.readSpans(File(p.dir(store.root), "spans.json").readText()) }.getOrDefault(emptyList())
        if (spans.size != p.scenes.size) { log("Subtitles: render the video again to add subtitle tracks."); return }
        val yt = YouTube(settings)
        val tracks = listOf(original(p) to p.scenes.map { it.say }) + localized.filter { it.value.lines.isNotEmpty() }.map { it.key to it.value.lines }.take(settings.subtitleTracks)
        var added = 0
        for ((code, lines) in tracks) {
            val name = com.videostudio.app.ai.Translate.nameOf(code)
            val err = yt.addCaption(videoId, code, name, com.videostudio.app.ai.Translate.srt(lines, spans))
            if (err == null) added++ else { log("Subtitles ($name): $err"); if (err == YouTube.NEEDS_SIGN_IN) break }
        }
        if (added > 0) log("Subtitles: $added language track(s) added; viewers pick theirs in the CC menu.")
    }

    /**
     * 3.31: one-tap posting through the owner's Buffer account: the video goes up to Buffer once, then one post per
     * chosen channel (Instagram Reel, Facebook Page Reel, TikTok video; YouTube Short if the owner ticked it there),
     * each with the caption made for that network. Returns one result line per channel.
     */
    fun postWithBuffer(p: Project): List<String> = postWithBuffer(p, null)

    /** 3.48: [onlyChannel] posts just that one waiting channel (BufferQueue). */
    fun postWithBuffer(p: Project, onlyChannel: String?): List<String> = postWithBuffer(p, onlyChannel, synced = false)

    /**
     * 3.49, owner: "set up Buffer so it handles 10, 20, 25 videos a day and I never face this again". The video is
     * uploaded once; each ticked channel books its next free slot (BufferPacer: evenly spread, under each network's
     * daily limit) and Buffer is told to publish at exactly that time, so posts go out on schedule even with the phone
     * off. Buffer holds at most [BufferQueue.SCHEDULE_AHEAD] future posts per channel (free plan: 10); the rest wait
     * on the phone, oldest first, and are handed over by themselves as slots open. Nothing is ever dropped: a channel
     * that is disconnected, removed or re-added (new id) keeps its videos until it is back.
     */
    internal fun postWithBuffer(p: Project, onlyChannel: String?, synced: Boolean): List<String> {
        if (settings.bufferKey.isBlank()) return listOf("Buffer: set the key and tap Check first.")
        val video = p.video(store.root)
        if (!video.exists()) return listOf("Render the video first.")
        val b = com.videostudio.app.upload.BufferPost(settings.bufferKey)
        val org = settings.bufferOrgId.ifBlank { runCatching { b.organizations().first().id }.getOrElse { return listOf("Buffer: ${it.message?.take(100)}") }.also { settings.bufferOrgId = it } }
        val live: Set<String>? = if (synced) BufferQueue.lastLive else BufferQueue.syncChannels(settings, b, org, log)
        val anyTag = "post|${p.id}|any|"
        val chosen = settings.bufferChannels.filter { it.id in settings.bufferChosen && (onlyChannel == null || it.id == onlyChannel) }
        if (chosen.isEmpty() || (live != null && live.isEmpty())) {
            // 3.50: nothing connected (or ticked) in Buffer: the video waits and is posted by itself once a channel is there.
            if (onlyChannel == null && settings.bufferPending.none { it.startsWith(anyTag) }) settings.bufferPending = settings.bufferPending + "${anyTag}${System.currentTimeMillis()}|0|any"
            return listOf(if (live != null && live.isEmpty() || settings.bufferChannels.isEmpty())
                "Buffer: no channel is connected in your Buffer account — open buffer.com, connect TikTok, Instagram and Facebook, then tap Check; this video then posts by itself"
                else "Buffer: no channel is ticked — tick your channels under Buffer key and channels; this video then posts by itself")
        }
        settings.bufferPending = settings.bufferPending.filter { !it.startsWith(anyTag) }
        val pacer = com.videostudio.app.upload.BufferPacer({ settings.bufferPacing }, { settings.bufferPacing = it })
        val now = System.currentTimeMillis()
        val out = ArrayList<String>()
        fun name(c: com.videostudio.app.upload.BufferPost.Channel) = com.videostudio.app.upload.BufferPost.label(c)
        fun mine(c: com.videostudio.app.upload.BufferPost.Channel) = settings.bufferPending.firstOrNull { it.startsWith("post|${p.id}|${c.id}|") }
        fun queue(c: com.videostudio.app.upload.BufferPost.Channel, failed: Boolean = false) {
            val old = mine(c)
            val f = old?.split("|")
            val added = f?.getOrNull(3) ?: now.toString()
            val fails = (f?.getOrNull(4)?.toIntOrNull() ?: 0) + (if (failed) 1 else 0)
            settings.bufferPending = settings.bufferPending.filter { it != old } + "post|${p.id}|${c.id}|$added|$fails|${c.service}"
        }
        fun unqueue(c: com.videostudio.app.upload.BufferPost.Channel) { settings.bufferPending = settings.bufferPending.filter { !it.startsWith("post|${p.id}|${c.id}|") } }
        fun at(t: Long) = java.time.format.DateTimeFormatter.ofPattern("EEE h:mm a").format(java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()))
        val todo = ArrayList<com.videostudio.app.upload.BufferPost.Channel>()
        for (c in chosen) {
            if (p.uploads.any { it.platform == c.service && it.url.startsWith("buffer:") }) { out += "${name(c)}: already posted"; unqueue(c); continue }
            if (live != null && c.id !in live) {
                queue(c)
                out += "${name(c)}: waiting — this channel is not connected in Buffer; open Buffer and connect it, then it posts by itself"
                log(out.last()); continue
            }
            if (BufferQueue.heldInBuffer(settings.bufferPending, c.id, now) >= BufferQueue.ahead(pacer, c.id)) {
                queue(c)
                out += "${name(c)}: waiting its turn (Buffer already holds its timed posts for this channel; handed over by itself as they go out)"
                log(out.last()); continue
            }
            // Oldest first: a video that waited longer for this channel goes before this one.
            val ownAdded = mine(c)?.split("|")?.getOrNull(3)?.toLongOrNull() ?: Long.MAX_VALUE
            if (BufferQueue.olderWaiting(settings.bufferPending, c.id, p.id, ownAdded)) {
                queue(c)
                out += "${name(c)}: waiting its turn (older videos go first; posts by itself)"
                log(out.last()); continue
            }
            todo += c
        }
        if (todo.isNotEmpty()) {
            step("Uploading to Buffer", 0f)
            val asset = runCatching { b.uploadVideo(video, org) { step("Uploading to Buffer", it) } }.getOrElse { e ->
                todo.forEach { queue(it) }
                return out + "Buffer: ${e.message?.take(140)} (will try again by itself)"
            }
            val credits = credits(p.dir(store.root))
            val title = p.ytTitle.ifBlank { p.displayTitle() }
            for (c in todo) {
                val text = com.videostudio.app.upload.Captions.forPlatform(com.videostudio.app.upload.BufferPost.captionKey(c.service), p, settings, credits)
                val slot = pacer.reserve(c.service, now)
                val due = if (slot <= now + 2 * 60_000L) null else slot
                val err = b.post(c, asset, text, title, settings.aiLabel, dueAt = due)
                if (err == null) {
                    out += if (due == null) "${name(c)}: posted" else "${name(c)}: scheduled — Buffer publishes it ${at(slot)} (phone can be off)"
                    unqueue(c)
                    if (settings.bufferNotice.startsWith(name(c))) settings.bufferNotice = ""
                    val postId = b.lastPostId ?: c.id
                    p.uploads.add(Upload(c.service, "buffer:$postId", "public", System.currentTimeMillis()))
                    // Buffer takes a post first and only later hears from the network: check it after it is due.
                    if (b.lastPostId != null) settings.bufferPending = settings.bufferPending + "check|${p.id}|${c.id}|$postId|$slot|0"
                } else {
                    pacer.release(c.service, slot)
                    val wait = com.videostudio.app.upload.BufferPacer.waitFor(err)
                    when {
                        com.videostudio.app.upload.BufferPacer.needsReconnect(err) -> {
                            settings.bufferNotice = "${name(c)}: open Buffer and reconnect this channel ($err)"
                            queue(c)
                            out += "${name(c)}: waiting — reconnect this channel in Buffer (${err.take(100)}); it posts by itself after that"
                        }
                        com.videostudio.app.upload.BufferPacer.bufferBusy(err) -> {
                            // Buffer's plan limit (not its hourly API limit): remember how many it really holds.
                            if (!err.contains("hourly", true) && !err.contains("429")) pacer.learnLimit(c.id, BufferQueue.heldInBuffer(settings.bufferPending, c.id, now))
                            queue(c)
                            out += "${name(c)}: waiting — Buffer is full or busy right now (${err.take(90)}); tries again by itself"
                        }
                        wait != null -> {
                            pacer.block(c.service, wait)
                            queue(c)
                            out += "${name(c)}: waiting — ${err.take(110)} (tries again by itself)"
                        }
                        (mine(c)?.split("|")?.getOrNull(4)?.toIntOrNull() ?: 0) + 1 >= BufferQueue.MAX_FAILS -> {
                            unqueue(c)
                            out += "${name(c)}: not uploaded — ${err.take(110)}"
                        }
                        else -> {
                            queue(c, failed = true)
                            out += "${name(c)}: waiting — ${err.take(110)} (tries again by itself)"
                        }
                    }
                }
                log(out.last())
            }
        }
        if (out.any { it.endsWith("posted") || it.contains(": scheduled") }) { p.status = Status.POSTED; store.save(p) }
        // 3.36: Buffer cannot send other languages; the direct YouTube sign-in adds them once the video is on the channel.
        if (chosen.any { it.service == "youtube" } && p.uploads.any { it.platform == "youtube" }) {
            step("Adding the 5 languages on YouTube", null)
            runCatching { addLanguagesToYouTube(p, waitMs = 4 * 60_000L) }.getOrNull()?.let { out += it }
            if (!File(p.dir(store.root), "yt_languages.txt").exists()) settings.languagesPending = settings.languagesPending + "${p.id}:${System.currentTimeMillis()}"
        }
        return out
    }

    /**
     * 3.32: the whole "Upload automatically" job in one place, so it can be resumed by itself after Android stops the app.
     * YouTube direct (when signed in, unless Buffer has a YouTube channel ticked), then Buffer (or Upload-Post).
     * Networks this video was already posted to are skipped, so a resumed job never posts twice.
     */
    fun autoPostAll(p: Project): String {
        val yt = com.videostudio.app.upload.YouTube(settings)
        val ytDirect = yt.configProblem() == null && yt.signedIn
        val chosen = settings.bufferChannels.filter { it.id in settings.bufferChosen }
        // 3.50: with a Buffer key the video always goes through Buffer (it waits there until a channel is connected),
        // never silently to Upload-Post (which answered 401 for the owner when Buffer had no channel).
        val useBuffer = settings.bufferKey.isNotBlank()
        val results = ArrayList<String>()
        val wantsYouTube = if (useBuffer) chosen.none { it.service == "youtube" } else "youtube" in settings.autoPostPlatforms
        if (wantsYouTube && ytDirect) {
            results += if (p.uploads.any { it.platform == "youtube" }) "YouTube: already posted"
            else runCatching { uploadYouTube(store.get(p.id) ?: p, "public"); "YouTube: posted" }.getOrElse { "YouTube: ${it.message?.take(80)}" }
        }
        val fresh = store.get(p.id) ?: p
        if (useBuffer) results += postWithBuffer(fresh)
        else if (settings.autoPostKey.isNotBlank()) {
            val rest = settings.autoPostPlatforms.filter { it != "youtube" || !ytDirect }
            if (rest.isNotEmpty()) results += if (fresh.uploads.any { it.platform == "uploadpost" }) "Upload-Post: already sent" else runCatching {
                val caps = com.videostudio.app.upload.Captions.all(listOf("tiktok", "instagram", "facebook", "youtube"), fresh, settings, credits(fresh.dir(store.root)))
                com.videostudio.app.upload.AutoPost(settings.autoPostKey).upload(fresh.video(store.root), settings.autoPostProfile, rest, fresh.ytTitle.ifBlank { fresh.displayTitle() }, caps, settings.autoPostPageId)
                    .also { fresh.uploads.add(Upload("uploadpost", rest.joinToString(","), "public", System.currentTimeMillis())); fresh.status = Status.POSTED; store.save(fresh) }
            }.getOrElse { "Upload-Post: ${it.message?.take(160)}" }
        }
        if (results.isEmpty()) results += "Nothing to upload to: set up Buffer (or Upload-Post) first."
        // 3.36: the voice in the 5 languages, after posting so it never holds the posts up (never fails the job).
        runCatching { makeDubs(store.get(p.id) ?: p) }.getOrDefault(emptyList()).takeIf { it.isNotEmpty() }
            ?.let { results += "Voice in ${it.size} languages ready (tap \"Voice languages\" to add them on YouTube)" }
        val line = results.joinToString(" · ")
        settings.setLastAutoPost(p.id, line)
        log(line)
        return line
    }

    /** Direct YouTube upload with the user's own Google Cloud client (advanced). */
    fun uploadYouTube(p: Project, visibility: String) {
        val video = p.video(store.root)
        if (!video.exists()) throw IllegalStateException("Render the video first.")
        step("Uploading to YouTube", 0f)
        log("Uploading to YouTube as $visibility…")
        val localized = translations(p)
        val result = YouTube(settings).upload(
            video, p.ytTitle.ifBlank { p.displayTitle() }, publishText(p, settings, forYouTube = true, credits = credits(p.dir(store.root))),
            p.hashtags, visibility, settings.aiLabel, p.madeForKids, p.paidPromotion,
            language = original(p), localizations = localized.mapValues { it.value.title to it.value.description },
        ) { step("Uploading to YouTube", it) }
        addSubtitles(p, result.id, localized)
        if (localized.isNotEmpty()) runCatching { File(p.dir(store.root), "yt_languages.txt").writeText(result.id) }
        p.uploads.add(Upload("youtube", result.url, visibility, System.currentTimeMillis()))
        p.status = Status.POSTED
        store.save(p)
        log("Posted: ${result.url}")
    }

    /**
     * Uploads now as private with a publish time; YouTube makes it public at that time on its own
     * servers, so nothing needs to run on the phone then.
     */
    fun uploadScheduled(p: Project) {
        val video = p.video(store.root)
        if (!video.exists()) throw IllegalStateException("Render the video first.")
        if (p.scheduledAt <= System.currentTimeMillis() + 60_000) throw IllegalStateException("The scheduled time has passed. Pick a new time.")
        step("Scheduling on YouTube", 0f)
        log("Uploading to YouTube, to go public ${scheduleText(p.scheduledAt, p.scheduleZone)}…")
        val localized = translations(p)
        val result = YouTube(settings).upload(
            video, p.ytTitle.ifBlank { p.displayTitle() }, publishText(p, settings, forYouTube = true, credits = credits(p.dir(store.root))),
            p.hashtags, "private", settings.aiLabel, p.madeForKids, p.paidPromotion,
            publishAt = java.time.Instant.ofEpochMilli(p.scheduledAt),
            language = original(p), localizations = localized.mapValues { it.value.title to it.value.description },
        ) { step("Scheduling on YouTube", it) }
        addSubtitles(p, result.id, localized)
        if (localized.isNotEmpty()) runCatching { File(p.dir(store.root), "yt_languages.txt").writeText(result.id) }
        p.uploads.add(Upload("youtube", result.url, "scheduled " + scheduleText(p.scheduledAt, p.scheduleZone), System.currentTimeMillis()))
        p.scheduleState = "uploaded"
        p.status = Status.POSTED
        store.save(p)
        log("Scheduled: ${result.url}")
    }

    companion object {
        const val BUILT_IN = "built-in writer"
        /** Longest the online step (voice, pictures, clips, logos) may take. */
        const val GATHER_LIMIT_MS = 75_000L
        /** Longest the free AI services get to write a script before the built-in writer takes over. */
        const val SCRIPT_LIMIT_MS = 150_000L
        /** 3.19: past this, a draft that passed every hard rule goes straight on (no editor round). */
        const val STUDIO_EDIT_BUDGET_MS = 60_000L
        /** 3.19: within 10% of the minimum length counts as long enough (no extra AI round for 3 missing words). */
        const val LENGTH_TOLERANCE = 0.9
        const val STUDIO_MARK = "[Live research by the premium studio]"

        /**
         * A speaking rate ("+4%") that brings [seconds] close to [target], changing the current rate by
         * at most 12 points (beyond that voices sound rushed or dragged). Null when it is already close.
         */
        fun fitRate(current: String, seconds: Double, min: Double = Prompts.MIN_SEC.toDouble(), max: Double = Prompts.MAX_SEC.toDouble()): String? {
            if (seconds <= 0 || seconds in min..max) return null
            val target = if (seconds < min) min + 2 else max - 2
            val r0 = current.trim().removeSuffix("%").toIntOrNull() ?: 0
            val wanted = ((1 + r0 / 100.0) * seconds / target - 1) * 100
            val r = wanted.toInt().coerceIn(r0 - 12, r0 + 12).coerceIn(-15, 30)
            if (kotlin.math.abs(r - r0) < 3) return null
            return (if (r >= 0) "+" else "") + r + "%"
        }

        /** "Thu Nov 27, 7:00 PM ET" in the audience's zone. */
        fun scheduleText(at: Long, zone: String): String {
            val z = runCatching { java.time.ZoneId.of(zone) }.getOrDefault(java.time.ZoneId.of("America/New_York"))
            val t = java.time.Instant.ofEpochMilli(at).atZone(z)
            return java.time.format.DateTimeFormatter.ofPattern("EEE MMM d, h:mm a", java.util.Locale.US).format(t) + " " + zoneShort(zone)
        }

        fun zoneShort(zone: String) = when (zone) {
            "America/New_York" -> "ET"; "America/Chicago" -> "CT"; "America/Denver" -> "MT"
            "America/Phoenix" -> "Arizona"; "America/Los_Angeles" -> "PT"; "America/Anchorage" -> "AKT"; "Pacific/Honolulu" -> "HT"
            else -> zone
        }

        /** Caption / description text. YouTube also gets the sources; everything gets the hashtags. */
        fun publishText(p: Project, s: Settings, forYouTube: Boolean = false, credits: List<String> = emptyList()): String {
            val sb = StringBuilder()
            val bn = Bangla.isOn(p)
            if (!forYouTube) sb.append(p.ytTitle.ifBlank { p.displayTitle() }).append("\n\n")
            if (p.description.isNotBlank()) sb.append(p.description.trim()).append("\n\n")
            if (p.commentQuestion.isNotBlank()) sb.append(p.commentQuestion.trim()).append("\n\n")
            if (forYouTube && p.sources.isNotEmpty()) {
                sb.append(if (bn) "তথ্যসূত্র:\n" else "Sources:\n")
                for (src in p.sources.take(8)) sb.append("• ").append(src.claim.take(80)).append(" — ").append(src.url).append("\n")
                sb.append("\n")
            }
            if (p.sensitive == "health") sb.append((if (bn) Bangla.NOT_MEDICAL else "For information only, not medical advice.") + "\n\n")
            if (p.sensitive == "finance") sb.append((if (bn) Bangla.NOT_FINANCIAL else "For information only, not financial advice.") + "\n\n")
            if (p.paidPromotion) sb.append((if (bn) Bangla.PAID else "Includes paid promotion.") + "\n\n")
            if (credits.isNotEmpty()) {
                if (forYouTube) {
                    sb.append(if (bn) "ছবির সূত্র:\n" else "Picture credits:\n")
                    for (c in credits.distinct().take(12)) sb.append("• ").append(c).append("\n")
                    sb.append("\n")
                } else sb.append(YouTubeCheck.shortCredits(credits).let { if (bn) Bangla.credits(it) else it }).append("\n\n")
            }
            if (s.aiLabel && s.aiLabelText.isNotBlank()) sb.append(if (bn) Bangla.aiLabel(s.aiLabelText) else s.aiLabelText.trim()).append("\n\n")
            sb.append((p.hashtags + if (forYouTube) listOf("shorts") else emptyList()).distinct().joinToString(" ") { "#$it" })
            return sb.toString().trim()
        }

        /** Credit lines of the pictures used in this video (written when it was made). */
        fun credits(dir: File): List<String> = runCatching {
            File(dir, "credits.txt").readLines().map { it.trim() }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

        fun words(f: File): List<Word> = runCatching {
            val a = JSONArray(f.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Word(o.getString("word"), o.getDouble("start"), o.getDouble("end"))
            }
        }.getOrDefault(emptyList())
    }
}
