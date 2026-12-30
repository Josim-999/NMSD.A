package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.BackupAi
import com.videostudio.app.ai.BrandSpotter
import com.videostudio.app.ai.ClaudeStudio
import com.videostudio.app.ai.Prompts
import com.videostudio.app.data.Project
import com.videostudio.app.data.Settings
import com.videostudio.app.render.Look
import com.videostudio.app.render.MotionPlan
import com.videostudio.app.render.Palettes
import com.videostudio.app.render.ScenePainter
import com.videostudio.app.upload.Captions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * Guards every feature the owner asked for, release after release (see FEATURES.md).
 * A new version must keep all of these; if one has to change, FEATURES.md and this test change
 * together, on purpose, never by accident.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FeatureGuardTest {
    private val settings = Settings(ApplicationProvider.getApplicationContext())

    @Test fun looksStylesAndMotionLibraryStayComplete() {
        assertEquals("14 style families (3.14: blueprint, synthwave, newsprint, chalkboard, cinema, minimal, comic, HUD added)", 14, Look.BACKGROUNDS)
        assertEquals(224, Look.COUNT)
        assertTrue("at least 8 colour palettes", Palettes.all.size >= 8)
        assertTrue("115+ motion techniques", MotionPlan.TOTAL >= 115)
        assertEquals(21, MotionPlan.TRANSITIONS.size)
        assertEquals(20, MotionPlan.ENTRANCES.size)
        assertEquals(15, MotionPlan.EMPHASIS.size)
        assertEquals(5.0, ScenePainter.HOOK_FX_END, 0.0) // hook intro: first 5 seconds
        assertTrue("backdrops behind talking scenes", ScenePainter.wantsBackdrop("statement") && !ScenePainter.wantsBackdrop("chart"))
    }

    @Test fun defaultsTheOwnerChose() {
        assertEquals("auto", settings.palette)          // palette rotates every video
        assertEquals("mix", settings.lookMode)          // every look family in rotation
        assertEquals("+0%", settings.voiceRate)
        assertTrue(settings.premiumScript)              // premium studio used whenever a key is set
        assertEquals("claude-opus-5-5", settings.premiumModel)
        assertTrue(settings.backdrops)                  // pictures/clips behind talking scenes
        assertTrue(settings.autoSwitchModels)           // free models switch automatically
    }

    @Test fun scriptRulesStayInEveryPrompt() {
        assertEquals(50, Prompts.MIN_SEC); assertEquals(60, Prompts.MAX_SEC)
        for (sec in listOf(50, 55, 60)) Prompts.wordRange(sec).let { assertTrue("$sec s -> $it", it.first >= 140 && it.last <= 160) }
        val prompt = Prompts.script(Project(id = "g", topic = "Why we dream"), "", "", "")
        for (rule in listOf("FACTS ONLY", "what_if", "myth_vs_fact", "loop", "brand", "domain", "\"query\"", "logo", "sources"))
            assertTrue("script prompt keeps: $rule", prompt.contains(rule))
        assertTrue(ClaudeStudio.researchPrompt(Project(id = "g", topic = "x"), java.time.LocalDate.now()).contains("FACTS:"))
    }

    @Test fun scriptsNeverStopAndLogosAreNeverMissed() {
        assertTrue("10 free AI services in the chain", BackupAi.all(settings.aiKeys()).size >= 9)
        assertEquals("ChatGPT" to "chatgpt.com", BrandSpotter.find("I asked ChatGPT."))
    }

    @Test fun captionsForEveryApp() {
        for (app in listOf("tiktok", "instagram", "facebook", "youtube", "x", "threads", "linkedin", "whatsapp")) assertTrue(app, app in Captions.RULES)
        assertEquals(5, Captions.RULES.getValue("instagram").maxTags)
    }

    @Test fun installableNoForbiddenPermissions() {
        val manifest = File("src/main/AndroidManifest.xml").readText()
        for (bad in listOf("BIND_ACCESSIBILITY_SERVICE", "READ_SMS", "SEND_SMS", "RECEIVE_SMS", "BIND_NOTIFICATION_LISTENER_SERVICE"))
            assertTrue("Play Protect blocks $bad", bad !in manifest)
    }

    @Test fun clipsAreNeverDecodedWhileRendering() {
        // 3.4: decoding a clip frame by frame inside the render made one frame take over a minute.
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("SceneMedia.Clip.prepare("))
        assertTrue("no lazy clip decoding during the render", !pipeline.contains("Lazy { SceneMedia.Clip.load("))
    }

    @Test fun preparedClipFramesLoadBack() {
        val dir = File("build/clip-frames-test").apply { deleteRecursively(); mkdirs() }
        repeat(5) { i ->
            val b = android.graphics.Bitmap.createBitmap(54, 96, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.rgb(40 * i, 80, 120)) }
            File(dir, "f%03d.jpg".format(i)).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
        }
        val clip = com.videostudio.app.render.SceneMedia.Clip.loadFrames(dir)!!
        assertEquals(54, clip.width)
        clip.release()
    }

    @Test fun oneRenderAtATimeAndClipsMatchTheScene() {
        // 3.5: several renders at once each ran ~3x slower; they now queue.
        assertEquals(1, com.videostudio.app.render.RenderGate.render.availablePermits())
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("RenderGate.acquire(RenderGate.render"))
        assertTrue(pipeline.contains("RenderGate.with(RenderGate.decode)"))
        // A queued video waits and can be stopped while waiting.
        val gate = java.util.concurrent.Semaphore(1); gate.acquire()
        var stop = false
        val t = Thread { Thread.sleep(300); stop = true }; t.start()
        assertTrue(!com.videostudio.app.render.RenderGate.acquire(gate, { stop }))
        gate.release()
        assertTrue(com.videostudio.app.render.RenderGate.acquire(gate, { false })); gate.release()
        // Clips must match the scene's words, like photos.
        val stock = File("src/main/java/com/videostudio/app/ai/Stock.kt").readText()
        val finder = File("src/main/java/com/videostudio/app/ai/MediaFinder.kt").readText()
        assertTrue("3.22: same check; about = the search words unless told otherwise", stock.contains("MediaFinder.relevance(about, slug)") && stock.contains("about: String = query"))
        assertTrue(finder.contains("relevance(query, h.optString(\"tags\")) < minRelevance(query)) return@mapNotNull null"))
        assertTrue(com.videostudio.app.ai.MediaFinder.relevance("man sleeping bed", "man sleeping in bed 4821") >= com.videostudio.app.ai.MediaFinder.minRelevance("man sleeping bed"))
        assertTrue(com.videostudio.app.ai.MediaFinder.relevance("man sleeping bed", "city traffic night 22") < com.videostudio.app.ai.MediaFinder.minRelevance("man sleeping bed"))
    }

    @Test fun lightAppAndSafeRenderRules() {
        // 3.6 rules: no heavy SDKs (the Claude SDK added ~10 MB and a newer Kotlin runtime), more memory for renders,
        // two frame buffers at most, pictures capped to the frame, and an automatic safe-mode retry.
        val gradle = File("build.gradle.kts").readText()
        for (heavy in listOf("com.anthropic", "jackson", "opentelemetry", "kotlin-reflect")) assertTrue("no $heavy dependency", heavy !in gradle)
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("android:largeHeap=\"true\""))
        val renderer = File("src/main/java/com/videostudio/app/render/VideoRenderer.kt").readText()
        assertTrue("two frame buffers per painter at most", renderer.contains("ArrayBlockingQueue<Bitmap>(if (threaded) 2 else 1)"))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("MediaLoad.fit(f)"))
        assertTrue("safe one-thread retry is always the last resort", pipeline.contains("RenderMode.ONE_THREAD)") && pipeline.contains("painter = newPainter()"))
    }

    @Test fun fastOneTapPipelineRules() {
        // 3.7: one tap -> online step with a time limit -> offline render on the graphics chip.
        assertTrue(settings.autoMake)
        assertTrue(settings.gpuRender)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("downloads have a time limit", pipeline.contains("GATHER_LIMIT_MS = 75_000L"))
        assertTrue("script step has a time limit", pipeline.contains("SCRIPT_LIMIT_MS = 150_000L"))
        assertTrue("voice records while pictures download", pipeline.indexOf("jobs += pool.submit") < pipeline.indexOf("EdgeTts.speak("))
        assertTrue("GPU first, then all CPU cores, then one thread", pipeline.contains("listOf(RenderMode.GPU)") && pipeline.contains("listOf(RenderMode.PARALLEL, RenderMode.ONE_THREAD)"))
        val renderer = File("src/main/java/com/videostudio/app/render/VideoRenderer.kt").readText()
        assertTrue("GPU frames keep exact timestamps (EGL present)", renderer.contains("lockHardwareCanvas") && renderer.contains("egl.present(i * 1_000_000_000L / fps)"))
        assertTrue("GPU output is checked for real pictures", renderer.contains("drew an empty frame"))
        for (f in listOf("ai/BackupAi.kt", "ai/Gemini.kt", "ai/MediaFinder.kt", "ai/Stock.kt"))
            assertTrue("$f has a call time limit", File("src/main/java/com/videostudio/app/$f").readText().contains("callTimeout("))
        assertTrue(File("src/main/java/com/videostudio/app/ui/NewVideoScreen.kt").readText().contains("it.render(q)"))
        assertTrue("a GPU render that kills the app switches that phone to the CPU", pipeline.contains("settings.gpuAttempt = true") && pipeline.contains("settings.gpuRender = false"))
    }

    @Test fun fastestRenderRules() {
        // 3.8: painters on every core, audio alongside the frames, encoder unpaced, live time left.
        val renderer = File("src/main/java/com/videostudio/app/render/VideoRenderer.kt").readText()
        assertTrue("audio is mixed and encoded alongside the video", renderer.contains("audioJob.submit<EncodedAudio> { encodeAudio(audioFile, audioPlan) }"))
        assertTrue("video waits for audio without stopping the frames", renderer.contains("mux.waiting.add("))
        assertTrue("encoder told not to pace at real time, with its own fallback", renderer.contains("KEY_OPERATING_RATE") && renderer.contains("Triple(true, true, false)"))
        assertTrue("frame i comes from painter i % workers", renderer.contains("val k = i % workers"))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("as many painters as memory allows", pipeline.contains("fun parallelWorkers()") && pipeline.contains("(cores / 2).coerceIn(2, 4)"))
        assertTrue("time left shown while rendering", pipeline.contains("left\""))
        assertTrue(File("src/main/java/com/videostudio/app/render/SceneMedia.kt").readText().contains("private val users = HashSet<Any>()"))
    }

    @Test fun reputationRules() {
        // 3.9: the specialist's audit. Nothing hallucinated, cut off, repeated or off-topic reaches the audience.
        assertTrue(settings.geminiPremium)
        assertTrue(settings.checkPictures)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("gate before every render", pipeline.contains("ContentGate.check(p, p.writer, BUILT_IN)") && pipeline.contains("Not made, to protect your channel"))
        assertTrue("built-in writer saves a draft only and never makes a video", pipeline.contains("p.writer = BUILT_IN") && pipeline.contains("throw GeminiQuotaError(\"No AI could write a checked script"))
        assertTrue("no pasted Wikipedia sentences to pad the length", !pipeline.contains("BuiltInWriter().facts(p.topic) }.getOrDefault(emptyList())\n            .map"))
        assertTrue("Gemini premium studio is used", pipeline.contains("GeminiStudio(settings.geminiKey"))
        assertTrue("backdrops from the script's own search, else the main topic (checked by Gemini); never words guessed from a line",
            pipeline.contains("MediaFinder.isAbstract(own)") && !pipeline.contains("MediaFinder.keywords(scene"))
        assertTrue("every picture checked", pipeline.contains("checkedPhoto(") && pipeline.contains("VisionCheck("))
        val painter = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue("years do not count up", painter.contains("val isYear"))
        assertTrue("text contrast guard", painter.contains("private fun readable(color: Int)") && painter.contains("ratio >= 4.5"))
        val prompts = File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText()
        for (rule in listOf("Stay on the exact topic", "COMPLETE phrase", "Never repeat a line", "never for years", "COMPLETE sentence"))
            assertTrue("prompt keeps: $rule", prompts.contains(rule))
    }

    @Test fun selfRepairAndClearKeyHelp() {
        // 3.10: a failing check is fixed by the AI before rendering; a free-tier key is explained, not hidden.
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("private fun fixScript(") && pipeline.contains("Fixing the script before making the video"))
        assertTrue("a used-up editor hands over to the free chain", pipeline.contains("// Free AI chain as the last editor."))
        assertTrue(pipeline.contains("Gemini.BILLING_HELP"))
        val gate = File("src/main/java/com/videostudio/app/ai/ContentGate.kt").readText()
        assertTrue("questions are complete phrases", gate.contains("endsWith(\"?\")"))
        assertTrue("topic by stems and title; drift beyond that is advice", gate.contains("fun topicStems(") && gate.contains("fun advice("))
    }

    @Test fun paidGeminiQualityAndKeyTest() {
        // 3.11: the owner's paid Gemini credit is used for scripts; quality settings per pass; key test in Settings.
        val studio = File("src/main/java/com/videostudio/app/ai/GeminiStudio.kt").readText()
        assertTrue("precise research and fact-check, lively writer", studio.contains("temperature = 0.2") && studio.contains("temperature = 0.75") && studio.contains("temperature = 0.35"))
        val gemini = File("src/main/java/com/videostudio/app/ai/Gemini.kt").readText()
        assertTrue(gemini.contains("fun test(testPreferred: List<String> = emptyList()): KeyTest") && gemini.contains("fun quotaDetail("))
        assertTrue(File("src/main/java/com/videostudio/app/ui/SettingsScreen.kt").readText().contains("Test my Gemini key"))
        assertTrue("a new key clears old quota marks", File("src/main/java/com/videostudio/app/data/Settings.kt").readText().contains("Gemini.forgetQuotas()"))
    }

    @Test fun originalAppGeminiModelsFirst() {
        // 3.12: scripts use the same Gemini API models as the owner's original app; 3.54 (owner's order): Gemini Hydrogen
        // is the main model and gemini-3.8-flash stays right behind it.
        assertEquals("gemini-4-hydrogen", settings.researchModel)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("preferred = listOf(settings.researchModel, settings.scriptModel)"))
    }

    @Test fun geminiHydrogenIsTheMainModel() {
        // 3.54 (owner: "Migrate this project to gemini-4-hydrogen", Google AI Studio's own migration prompt).
        assertEquals("gemini-4-hydrogen", com.videostudio.app.ai.Gemini.MAIN_MODEL)
        val chain = com.videostudio.app.ai.Gemini.premiumChain(listOf("models/gemini-3.8-flash", "models/gemini-4-hydrogen", "models/gemini-pro-latest", "models/gemini-3.7-flash"))
        assertEquals("Hydrogen first, 3.8 Flash next, Pro last", listOf("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.7-flash", "gemini-pro-latest"), chain)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("3.8 Flash stays right behind Hydrogen", pipeline.contains("fallbacks = listOf(Gemini.PREVIOUS_MAIN, \"gemini-3.7-flash\""))
        assertTrue("retired Gemini 2.x models left out", com.videostudio.app.ai.Gemini.FALLBACK_MODELS.none { it.startsWith("gemini-2") })
        assertEquals("low", com.videostudio.app.ai.Gemini.thinkingConfig("gemini-4-hydrogen", "low")!!.getString("thinkingLevel"))
    }

    @Test fun accurateLogosAndMorePictures() {
        // 3.13: the owner never wants to see a wrong logo again; 5-10 relevant pictures per video.
        val finder = File("src/main/java/com/videostudio/app/ai/MediaFinder.kt").readText()
        assertTrue("every logo candidate is checked", finder.contains("verify: ((Logo, File) -> Boolean)? = null") && finder.contains("if (accept(v))") && finder.contains("wd != null && accept(wd)") && finder.contains("if (accept(r))"))
        assertTrue("no blurry logos", finder.contains("opt.outWidth >= 128") && finder.contains(">= 200"))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("vision?.isOfficialLogo(f, name, scene.domain)") && pipeline.contains("null -> l is Logo.Vector || f.name.startsWith(\"wdlogo_\")"))
        assertTrue(pipeline.contains("BrandSpotter.mark(p.scenes, p.topic + \" \" + p.title)"))
        assertTrue("pictures of the main topic when a scene has no search", pipeline.contains("vision != null && topicQuery.isNotBlank() -> topicQuery"))
        assertTrue("3.13: 3-5 photo scenes; 3.27 (owner): 5-8", File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().contains("use \"photo\" for 5 to 8 scenes"))
    }

    @Test fun scriptPathAndStyleRotation() {
        // 3.14: the proven script path always gets its own full time; a free-tier key skips the premium studio.
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("Gemini.keyOnFreeTier != true) studios += GeminiStudio("))
        assertTrue("the proven path resets its time limit", Regex("The proven path gets its own full time limit[\\s\\S]{0,120}scriptDeadline = System.currentTimeMillis\\(\\) \\+ SCRIPT_LIMIT_MS").containsMatchIn(pipeline))
        assertTrue("style memory covers all 14 families", File("src/main/java/com/videostudio/app/data/Settings.kt").readText().contains("v.take(16)"))
    }

    @Test fun storyJudgeSplit3dAndFastScript() {
        // 3.15: one story per video, viewer as judge, A/B verdict ending, 3D split screen, faster script step.
        val prompts = File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText()
        assertTrue(prompts.contains("STORY, JUDGE AND VALUE") && prompts.contains("ONE video = ONE story") && prompts.contains("\"verdict\""))
        assertTrue("judge format", prompts.contains("- judge: one real case with two sides"))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("verdict goes on the outro", pipeline.contains("optJSONObject(\"verdict\")"))
        assertTrue("Gemini Flash first for the script", pipeline.contains("g.generate(prompt, settings.researchModel, json = true"))
        assertTrue("editor only when the draft fails a check", pipeline.contains("needsEdit"))
        assertTrue(pipeline.contains("split3d = split3d"))
        assertEquals("3.16: the owner asked for 3D in every video", "always", settings.split3dMode)
        val painter = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue(painter.contains("fun verdictOutro(") && painter.contains("fun split3dPanel("))
        assertTrue("10 shots in 3.15, 11 since 3.16", com.videostudio.app.render.Scene3D.SHOTS.size >= 11)
        assertTrue(File("src/main/java/com/videostudio/app/ui/SettingsScreen.kt").readText().contains("3D split screen"))
    }

    @Test fun fastScriptsAnd3dEveryVideo() {
        // 3.16: the owner said scripts were still slow and no 3D appeared. Thinking levels, one editor pass, 3D on by default.
        val studio = File("src/main/java/com/videostudio/app/ai/GeminiStudio.kt").readText()
        assertTrue("3.18: every step thinks \"low\" (measured fastest, same quality)", studio.contains("thinking = \"low\"") && !studio.contains("thinking = \"high\""))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Gemini.kt").readText().contains("fun thinkingConfig("))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("topic advice alone never costs an editor round (3.19: a missing judge poll/verdict does)",
            Regex("val needsEdit = hard.isNotEmpty\\(\\) \\|\\| JudgeMode.advice\\(p\\).isNotEmpty\\(\\) \\|\\| \\(check.score < 80").containsMatchIn(pipeline) && !Regex("val needsEdit[^\\n]*ContentGate.advice").containsMatchIn(pipeline))
        assertTrue("timings in the log", pipeline.contains("Script time: "))
        assertTrue(File("src/main/java/com/videostudio/app/ui/NewVideoScreen.kt").readText().contains("Section(\"3D animation\")"))
        assertEquals("3d-word", com.videostudio.app.render.Scene3D.SHOTS[10])
        val painter = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue("mid-video judge poll", painter.contains("You be the judge"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().contains("Questions that pull comments"))
    }

    @Test fun audienceIsJudgeInEveryVideo() {
        // 3.17: owner: "Make audience as judge". Poll + verdict guaranteed, never an invented claim.
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("JudgeMode.ensure(p)"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/ContentGate.kt").readText().contains("out += JudgeMode.advice(p)"))
        val prompts = File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText()
        assertTrue(prompts.contains("REQUIRED in every video: make the viewer the JUDGE") && prompts.contains("like a fair trial"))
    }

    @Test fun lockedScriptSpeedAndBackgroundFinish() {
        // 3.19: owner: the script must be as fast as possible, stay fast in every later update, and finish when the app is closed.
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("ContentGate.dropRepeats(p)") && pipeline.contains("LENGTH_TOLERANCE"))
        assertTrue(File("src/main/java/com/videostudio/app/work/BackgroundJob.kt").readText().contains("fun scheduleResume("))
        assertTrue(File("src/main/java/com/videostudio/app/ui/NewVideoScreen.kt").readText().contains("fun BackgroundWorkCard()"))
        assertTrue("the live speed test exists", File("src/test/java/com/videostudio/app/LiveScriptSpeedTest.kt").readText().contains("SPEED_LIMIT_S = 90"))
        assertTrue("speed rule in the ledger", File("../FEATURES.md").readText().contains("SCRIPT SPEED IS LOCKED"))
    }

    @Test fun halfAndHalfWithRelevant3d() {
        // 3.20, owner: exact halves (pictures and info on top, 3D below) and only 3D that matches the content and voice.
        val painter = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue(painter.contains("val SPLIT_INFO = RectF(0f, 0f, 1080f, 960f)") && painter.contains("val SPLIT_3D = RectF(0f, 960f, 1080f, 1920f)"))
        assertTrue("the logo coin uses the official logo", painter.contains("drawLogoTile(cv, l, x, y, size, -1f)"))
        val shots = com.videostudio.app.render.Scene3D.SHOTS
        for (name in listOf("logo-coin", "phone", "rocket", "clock", "padlock", "people", "trend-up", "trend-down", "skyline", "lightbulb", "scales", "3d-word")) assertTrue(name, name in shots)
        assertEquals("no subject named: the key word in 3D, never filler", "3d-word", shots[com.videostudio.app.render.Scene3D.pick("statement", "Nobody expected this", 2, -1)])
        assertTrue(File("../../CLAUDE.md").readText().contains("3D must match what the scene says"))
    }

    @Test fun naturalVoicesAndAi3dLibrary() {
        // 3.21, owner: only natural human voices (never robotic), and AI/digital 3D, always different and relevant.
        assertEquals("gemini-3.8-flash-tts", com.videostudio.app.voice.GeminiTts.MODELS.first())
        assertTrue("natural Gemini voice on by default", settings.expressiveVoice)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("never the phone's robotic voice", !pipeline.contains("DeviceTts.speak(") && pipeline.contains("throw NoNaturalVoice("))
        assertTrue(File("src/main/java/com/videostudio/app/work/BackgroundJob.kt").readText().contains("KIND_VIDEO -> {"))
        val shots = com.videostudio.app.render.Scene3D.SHOTS
        for (n in listOf("neural-net", "ai-chip", "server-racks", "cloud", "robot", "chat", "laptop-code", "signal", "blockchain", "vision-eye", "vr-headset", "battery", "search", "gears", "quantum", "data-stream")) assertTrue(n, n in shots)
        assertTrue("3.22: the painter uses the shared plan, which picks fresh shots", File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText().contains("Scene3D.planShots(") && File("src/main/java/com/videostudio/app/render/Scene3D.kt").readText().contains("val first = pickFresh("))
        assertTrue(File("../../CLAUDE.md").readText().contains("Only natural human voices"))
    }

    @Test fun realThreeDClipsInTheBottomHalf() {
        // 3.22, owner: Zach D Films-style bottom half, free and best quality: real 3D-rendered clips, cinematic 3D otherwise.
        assertTrue(settings.stageClips)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("finder.pixabayVideo(subject, f, seconds, animation = true)") && pipeline.contains("\"\$subject 3d animation\""))
        assertTrue("checked by Gemini", pipeline.contains("fits(mid, \"\$subject (3D animation)\", scene.say)"))
        val painter = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue(painter.contains("private val stage: Map<Int, SceneMedia.Lazy>") && painter.contains("Built-in 3D with a cinematic look"))
        assertTrue(File("../../CLAUDE.md").readText().contains("real 3D-rendered clips"))
    }

    @Test fun everyFreeLlmApiFromTheList() {
        // 3.23, owner: all free providers from awesome-free-llm-apis as script writers (the paid Gemini key stays first).
        val ids = com.videostudio.app.ai.BackupAi.all(com.videostudio.app.ai.BackupAi.Keys()).map { it.id }
        for (id in listOf("llm7", "modelscope", "opencode", "gonka", "ollama", "kilo", "cohere", "agnes", "xai", "chutes", "glhf", "ovh")) assertTrue(id, id in ids)
        assertTrue(ids.size >= 21)
        assertTrue(File("src/main/java/com/videostudio/app/ui/SettingsScreen.kt").readText().contains("KeyRow(\"llm7\""))
    }

    @Test fun thousandsOfDifferent3dLooksAndLatestAi() {
        // 3.24, owner: no repeated 3D structures (every scene a new look, recent videos remembered); latest AI as examples.
        assertTrue(com.videostudio.app.render.Scene3D.SHOTS.size >= 50)
        assertTrue("3.24: 3,072 looks; 3.25: 2,048 styles, 98,304 looks", com.videostudio.app.render.StageLooks.STYLES >= 2048 && com.videostudio.app.render.StageLooks.TOTAL >= 98304)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("StageLooks.plan(p.scenes, ") && pipeline.contains("settings.stageHistory = stageLooks.map { it.key } + settings.stageHistory"))
        assertTrue(File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText().contains("scene3d.material = look.material"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().contains("Latest AI only:"))
    }

    @Test fun twoThousandStylesAtTheRightMoment() {
        // 3.25, owner: 1,000-2,000 more 3D styles, each used at the correct time.
        assertTrue("2,048 general + AI/tech/ICT styles", com.videostudio.app.render.StageLooks.STYLES >= 5200)
        val p = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue(p.contains("stageLight(c, r, look.light, lt)") && p.contains("stageMotion(c, look.motion, lt)"))
        assertTrue("fits the moment", File("src/main/java/com/videostudio/app/render/StageLooks.kt").readText().contains("fun mood(s: Scene, index: Int, last: Int): Mood"))
    }

    @Test fun noAnimationTwiceAndTechStyles() {
        // 3.25, owner: never the same animation twice in a video; AI/tech/ICT styles from smart tech creators.
        val sc = File("src/main/java/com/videostudio/app/render/Scene3D.kt").readText()
        assertTrue(sc.contains("never the same animation twice in one video") && sc.contains("private val FALLBACK"))
        val looks = File("src/main/java/com/videostudio/app/render/StageLooks.kt").readText()
        for (n in listOf("\"glitch\"", "\"x-ray\"", "\"circuit board\"", "\"code rain\"", "\"data tunnel\"", "\"HUD rings\"", "\"blueprint grid\"", "\"cyber cyan\"", "\"matrix green\"")) assertTrue(n, looks.contains(n))
        assertTrue("research stays fast", File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().contains("at most two, from the searches you already do; no extra searching"))
    }

    @Test fun fastFlashBeforeProWhenTheMainModelFails() {
        // 3.25, owner's choice: a briefly unavailable 3.8 Flash falls back to other Flash models, not a slow Pro (347 s seen).
        val chain = com.videostudio.app.ai.Gemini.premiumChain(listOf("gemini-3.8-flash", "gemini-3.7-flash", "gemini-pro-latest", "gemini-3.1-pro-preview"), listOf("gemini-3.8-flash"))
        assertEquals(listOf("gemini-3.8-flash", "gemini-3.7-flash"), chain.take(2))
    }

    @Test fun freeFirstPaidLast() {
        // 3.26, owner: free AIs first (free Gemini keys, then every free AI raced), the paid Gemini key only as the last resort.
        assertTrue(settings.freeFirst)
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.indexOf("freeGemini(prompt, json = true, search = false)") < pipeline.indexOf(".race(prompt, isScript)") &&
            pipeline.indexOf(".race(prompt, isScript)") < pipeline.indexOf("(last resort)"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText().contains("fun race("))
        assertTrue(File("../../CLAUDE.md").readText().contains("Free first, paid last"))
    }

    @Test fun charactersLogosForEveryToolAndMorePictures() {
        // 3.27, owner: 3D characters doing tasks (trending), a logo for every company and tool, 15-20 pictures a video.
        val shots = com.videostudio.app.render.Scene3D.SHOTS
        for (n in listOf("char-walking", "char-typing", "char-thinking", "char-presenting", "char-celebrating", "char-detective")) assertTrue(n, n in shots)
        assertTrue(File("src/main/java/com/videostudio/app/ai/BrandSpotter.kt").readText().contains("fun findAll("))
        val pipeline = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pipeline.contains("for (b in scene.brands)") && pipeline.contains("aim: 15-20"))
        assertTrue("logos visible in the split screen", File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText().contains("val cy = if (split3d) 345f else 244f"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().contains("EVERY company, app, product and AI tool a line names must get its logo"))
    }

    @Test fun pagePostingAndAutoPost() {
        // 3.28, owner: sign in once to Instagram, the Facebook PAGE and TikTok; uploads go to the Page; one-click like posting services.
        assertTrue(com.videostudio.app.upload.Share.target("facebook_page")!!.packages.contains("com.facebook.pages.app"))
        val settingsUi = File("src/main/java/com/videostudio/app/ui/SettingsScreen.kt").readText()
        assertTrue(settingsUi.contains("Section(\"Connected accounts\")") && settingsUi.contains("Choose your Facebook Page"))
        assertTrue(File("src/main/java/com/videostudio/app/upload/AutoPost.kt").readText().contains("fun facebookPages(") )
        assertTrue("3.28 Upload directly; 3.29 automatic upload first", File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText().contains("Section(\"Upload automatically (no app opens)\")"))
        assertTrue("Android 11+ must be able to see Business Suite", File("src/main/AndroidManifest.xml").readText().contains("<package android:name=\"com.facebook.pages.app\" />"))
    }

    @Test fun automaticUploadLikeYouTube() {
        // 3.29, owner: upload to TikTok, Instagram, the Facebook Page and YouTube automatically, without opening any app.
        val ps = File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText()
        assertTrue("automatic upload comes before the open-each-app fallback", ps.indexOf("Upload automatically (no app opens)") in 1 until ps.indexOf("Or post in each app yourself"))
        assertTrue("setup right on the video screen", ps.contains("private fun AutoPostSetup(app: App)"))
        assertTrue("YouTube in the same button", ps.contains("pipeline.uploadYouTube(") && com.videostudio.app.upload.AutoPost.PLATFORMS.contains("youtube"))
    }

    @Test fun picturesLanguagesAndReelsTactics() {
        // 3.30, owner: 15-20 relevant pictures in every video (not 0-2), multi-language for viewers in every country,
        // and the reference Reels page's tactics.
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue("every scene fills its picture slots through the ladder", pl.contains("fun slots(i: Int)") && pl.contains("ladder += \"\" to \"@topic\""))
        assertTrue("Wikipedia article photos", File("src/main/java/com/videostudio/app/ai/MediaFinder.kt").readText().contains("fun articleImages(title: String)"))
        assertTrue("translated titles and subtitle tracks on YouTube", pl.contains("addSubtitles(p, result.id, localized)") && File("src/main/java/com/videostudio/app/upload/YouTube.kt").readText().contains("put(\"localizations\""))
        assertTrue("delayed reveal and teaser", File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().let { it.contains("DELAYED REVEAL") && it.contains("\"teaser\"") })
    }

    @Test fun bufferOneTapAndNoRepeatTopics() {
        // 3.31, owner: one-click uploads to Facebook, Instagram and TikTok like YouTube (through the owner's Buffer),
        // and never make the same topic twice.
        val bp = File("src/main/java/com/videostudio/app/upload/BufferPost.kt").readText()
        assertTrue("Buffer upload + per-network Reels", bp.contains("fun uploadVideo(video: File, organizationId: String") && bp.contains("put(\"type\", \"reel\")") && bp.contains("\"tiktok\" ->"))
        val ui = File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText()
        assertTrue("Buffer setup and one button, Upload-Post kept", ui.contains("BufferSetup(app)") && ui.contains("BufferUpload(app, p, freshProject)") && ui.contains("AutoPostSetup(app)"))
        assertTrue("Buffer job", File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText().contains("fun postWithBuffer(p: Project)"))
        val nv = File("src/main/java/com/videostudio/app/ui/NewVideoScreen.kt").readText()
        assertTrue("repeat topics blocked", nv.contains("TopicMemory.repeats(topic, history)") && nv.contains("(repeats.isEmpty() || newAngle)") && nv.contains("s.addUsedTopic(p.topic)"))
        assertTrue("AI told what was already made", File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText().contains("ALREADY MADE on this subject"))
    }

    @Test fun jobsFinishByThemselvesAndCloudCopy() {
        // 3.32, owner: once started, a video must finish even if the app is minimised, closed or killed;
        // use free servers (GitHub) too.
        val jobs = File("src/main/java/com/videostudio/app/work/Jobs.kt").readText()
        assertTrue("jobs saved and resumed", jobs.contains("class PendingJobs") && jobs.contains("fun resumePending(): Int") && jobs.contains("fun run(projectId: String, kind: String, extra: String = \"\""))
        assertTrue("resumed on every app start", File("src/main/java/com/videostudio/app/App.kt").readText().contains("jobs.resumePending()"))
        assertTrue("watchdog", File("src/main/java/com/videostudio/app/work/BackgroundJob.kt").readText().contains("fun scheduleWatch("))
        assertTrue("sticky service", File("src/main/java/com/videostudio/app/work/JobService.kt").readText().contains("return START_STICKY"))
        assertTrue("never posts twice", File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText().contains("fun autoPostAll(p: Project)"))
        val cloud = File("src/main/java/com/videostudio/app/cloud/CloudMake.kt").readText()
        assertTrue("free cloud phone", cloud.contains("reactivecircus/android-emulator-runner") && cloud.contains("fun collect(context: Context): Int") && cloud.contains("fun putSecret("))
        assertTrue("cloud copy started with every video", jobs.contains("CloudMake.sendInBackground("))
    }

    @Test fun zackStudioEverywhereSolidPeopleAndStoryProps() {
        // 3.34, owner: "avoid this disgusting wireframe/tunnel thing; Zack D. Films style everywhere in the 3D half" (top half keeps pictures).
        val sc = File("src/main/java/com/videostudio/app/render/Scene3D.kt").readText()
        assertTrue(sc.contains("var studio = true") && sc.contains("STUDIO_MATERIAL") && sc.contains("private fun studioBody("))
        val painter = File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText()
        assertTrue(painter.contains("val insideView = clip == null") && painter.contains("studioLight(c, r, look.light, lt)"))
        val shots = com.videostudio.app.render.Scene3D.SHOTS
        for (n in listOf("story-price-tag", "story-cash-register", "story-stamp", "story-ranked-list", "story-calendar", "story-choices",
            "story-crowd-percent", "story-shop", "inside-kidney")) assertTrue(n, n in shots)
        assertEquals("story-crowd-percent", shots[com.videostudio.app.render.Scene3D.pick("statement", "Only 3% of them bought a jar", 2, -1)])
        assertEquals("story-stamp", shots[com.videostudio.app.render.Scene3D.pick("statement", "Weeks later she was fired", 2, -1)])
    }

    @Test fun headlineThenHandsOffAndInsideViews() {
        // 3.33, owner: put the headline and walk away (offline, used-up AIs, no voice: it continues by itself).
        val jobs = File("src/main/java/com/videostudio/app/work/Jobs.kt").readText()
        assertTrue(jobs.contains("private fun retryPlan(") && jobs.contains("fun resumePending(force: Boolean): Int") && jobs.contains("fun wakeLater()"))
        assertTrue(jobs.contains("q.writer == Pipeline.BUILT_IN") && jobs.contains("copy(kind = KIND_RENDER"))
        assertTrue(File("src/main/java/com/videostudio/app/work/BackgroundJob.kt").readText().contains("fun scheduleOnline("))
        assertTrue(File("src/main/java/com/videostudio/app/App.kt").readText().contains("registerDefaultNetworkCallback"))
        // 3.33, owner: the 3D half shows the inside of what the line talks about (Zack D. Films style).
        val shots = com.videostudio.app.render.Scene3D.SHOTS
        for (n in listOf("inside-data-center", "inside-chip", "inside-heart", "inside-brain", "inside-battery", "inside-electric-car", "inside-phone",
            "inside-lungs", "inside-undersea-cable", "inside-rocket", "inside-virus-and-cell", "inside-solar-power", "inside-ai-model", "inside-bank", "inside-the-earth")) assertTrue(n, n in shots)
        assertEquals("inside-data-center", shots[com.videostudio.app.render.Scene3D.pick("statement", "Inside a data center the servers never sleep", 2, -1)])
        // 3.34: the inside views' studio sky now stands behind every built-in shot (studioSky keeps each inside view's own sky).
        assertTrue(File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText().contains("scene3d.studioSky(") &&
            File("src/main/java/com/videostudio/app/render/Scene3D.kt").readText().contains("isInside(k) -> Explainer3D.skyFor(k - INSIDE, stage)"))
    }

    @Test fun freeCloudWithoutSetupAndRendersThatResume() {
        // 3.35, owner: "offline or minimised, the work must still get done; it must never go back to 30 minutes of rendering".
        val fc = File("src/main/java/com/videostudio/app/cloud/FreeCloud.kt").readText()
        assertTrue(fc.contains("fun submitInBackground(") && fc.contains("fun tick(") && fc.contains("OAEPParameterSpec(\"SHA-256\""))
        assertTrue(File("../../.github/workflows/cloud-worker.yml").readText().contains("id-token: write"))
        assertTrue(File("../cloud/worker/worker.py").readText().contains("def next_worker"))
        assertTrue(File("../cloud/keyserver/api/open.js").readText().contains("job_workflow_ref"))
        val jobs = File("src/main/java/com/videostudio/app/work/Jobs.kt").readText()
        assertTrue(jobs.contains("FreeCloud.submitInBackground(context, projectId)"))
        val r = File("src/main/java/com/videostudio/app/render/VideoRenderer.kt").readText()
        assertTrue(r.contains("checkpoint: File? = null") && r.contains("private fun joinPieces("))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains("checkpoint = pieces") && pl.contains("savedVoice(dir, voiceKey)"))
        assertTrue(File("src/main/java/com/videostudio/app/cloud/CloudMake.kt").readText().contains("putBoolean(\"cloud_free_on\", false)"))
    }

    @Test fun fiveLanguagesOnEveryVideo() {
        // 3.36, owner: "3-5 languages most people know (Bangla, Hindi, Spanish, French...) on all my videos, every platform".
        val t = File("src/main/java/com/videostudio/app/ai/Translate.kt").readText()
        assertTrue(t.contains("val FIVE = listOf(\"hi\", \"bn\", \"es\", \"fr\", \"pt\")") && t.contains("fun withFive("))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains("fun makeDubs(") && pl.contains("fun addLanguagesToYouTube(") && pl.contains("audioplan.json"))
        val yt = File("src/main/java/com/videostudio/app/upload/YouTube.kt").readText()
        assertTrue(yt.contains("fun findUpload(") && yt.contains("fun setLocalizations(") && yt.contains("put(\"defaultAudioLanguage\", \"en\")"))
        assertTrue(File("src/main/java/com/videostudio/app/work/Languages.kt").exists())
    }

    @Test fun keysSurviveAReinstall() {
        // 3.37, owner: "I reinstalled and the script error came back; solve it permanently".
        val b = File("src/main/java/com/videostudio/app/data/SettingsBackup.kt").readText()
        assertTrue(b.contains("fun save(") && b.contains("fun restore(") && b.contains("if (!hasKeys(context)"))
        assertTrue(File("src/main/java/com/videostudio/app/App.kt").readText().contains("SettingsBackup.watch(this)"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Gemini.kt").readText().contains("retryMarked: Boolean = false"))
        assertTrue(File("src/main/java/com/videostudio/app/ui/RestoreKeys.kt").readText().contains("fun RestoreKeysCard("))
    }

    @Test fun oneFileForAllFreeKeys() {
        // 3.38, owner: "collect every free AI key the app supports into one file I can import".
        val kf = File("src/main/java/com/videostudio/app/data/KeysFile.kt").readText()
        assertTrue(kf.contains("fun template(") && kf.contains("fun import(") && kf.contains("aistudio.google.com/apikey"))
        assertTrue(File("src/main/java/com/videostudio/app/data/KeysFileWriter.kt").readText().contains("VideoStudio-keys.txt"))
        assertTrue(File("src/main/java/com/videostudio/app/ui/RestoreKeys.kt").readText().contains("Import keys from a file"))
    }

    @Test fun restoreAcceptsTheKeysFileToo() {
        // 3.39, owner: the Restore button rejected a good keys file; it must accept any key-bearing file.
        assertTrue(File("src/main/java/com/videostudio/app/data/SettingsBackup.kt").readText().contains("KeysFile.import(context, text)"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText().contains("\"referrer\", \"videostudio\""))
    }

    @Test fun perMinuteBusyWaitsAndRetriesFreeInsteadOfFailing() {
        // 3.40, owner: "make it run on free" — a per-minute limit must wait-and-retry the free AI, not give up.
        val g = File("src/main/java/com/videostudio/app/ai/Gemini.kt").readText()
        assertTrue(g.contains("perMinute: Boolean = false") && g.contains("perMinute = true"))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains("fun attemptFree()") && pl.contains("quota?.perMinute == true") && pl.contains("trying the free AI again"))
        assertTrue(File("src/main/java/com/videostudio/app/work/Jobs.kt").readText().contains("t.perMinute"))
    }

    @Test fun fourFreeAisWorkWithNoKeyAtAll() {
        // 3.41, owner: "all free AIs should work without me putting a key" — enable every genuinely keyless tier.
        // Honest limit: only providers with a real anonymous tier (OVH, Pollinations, OpenRouter :free, Kilo gateway);
        // the rest still need their own free key (each is created by the signed-in owner, never scraped or embedded).
        val on = BackupAi.all(BackupAi.Keys(keyless = true)).associateBy { it.id }
        for (id in listOf("ovh", "pollinations", "openrouter", "kilo"))
            assertTrue("$id must run keyless", on.getValue(id).usable)
    }

    @Test fun moreKeylessWritersAndRefreshedPollinations() {
        // 3.42, owner: "find more free AIs without keys and use them all for script generation".
        val on = com.videostudio.app.ai.BackupAi.all(com.videostudio.app.ai.BackupAi.Keys(keyless = true)).associateBy { it.id }
        // Pollinations' keyless route is the legacy text host + /openai (gen.pollinations.ai now needs a key).
        assertEquals("https://text.pollinations.ai", on.getValue("pollinations").base)
        assertEquals("/openai", on.getValue("pollinations").chatPath)
        // AI Horde: a no-account keyless writer, always usable, tried last.
        assertTrue("ai horde runs with no key", on.getValue("aihorde").usable)
    }

    @Test fun canGoBackToAPreviousVersion() {
        // 3.43, owner: "take back an update — going to a previous version should be possible".
        val apk = File("src/main/java/com/videostudio/app/data/ApkArchive.kt").readText()
        assertTrue(apk.contains("fun archiveCurrent(") && apk.contains("fun openForInstall(") && apk.contains("Download/VideoStudio/versions"))
        assertTrue(File("src/main/java/com/videostudio/app/App.kt").readText().contains("ApkArchive.archiveCurrent(this)"))
        assertTrue(File("src/main/java/com/videostudio/app/ui/RestoreKeys.kt").readText().contains("fun PreviousVersionsCard("))
        assertTrue(File("src/main/java/com/videostudio/app/ui/SettingsScreen.kt").readText().contains("PreviousVersionsCard()"))
    }

    @Test fun skillLibrariesAndRefreshedNoKeyWriters() {
        // 3.44, owner: "use the 3 skills (lemo-opuscar, pixelfx, video-shotcraft) in the app; all free AIs without keys".
        val fx = File("src/main/java/com/videostudio/app/render/SkillFx.kt").readText()
        assertTrue(fx.contains("fun drawBursts(") && fx.contains("fun drawShots(") && fx.contains("fun drawFinish("))
        assertTrue(fx.contains("pixelfx") && fx.contains("video-shotcraft") && fx.contains("lemo-opuscar"))
        assertTrue(File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText().contains("3.44 SkillFx"))
        assertTrue(File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText().contains("skillFx = settings.skillFx"))
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue(ai.contains("\"https://api.kilo.ai/api/gateway\", k.kilo") && ai.contains("\"kilo-auto/free\""))
        assertTrue(ai.contains("\"Meta-Llama-3_3-70B-Instruct\"") && ai.contains("\"openrouter/free\""))
    }

    @Test fun builtInKeysSevenNoKeyWritersAndBufferStatus() {
        // 3.45, owner: "keys must work after uninstall/reinstall and on another device; use every no-key AI; show which
        // Buffer platform uploaded; remove the key-recovery card from the front page".
        assertTrue(File("src/main/java/com/videostudio/app/App.kt").readText().contains("BundledKeys.apply(this)"))
        assertTrue(File("build.gradle.kts").readText().contains("sourceSets[\"main\"].assets.srcDir(bundledKeysDir)"))
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue(ai.contains("needsKey = !k.keyless && k.llm7.isBlank()") && ai.contains("needsKey = !k.keyless && k.openCode.isBlank()"))
        assertTrue(File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText().contains("fun bufferStatusRows("))
        assertTrue(!File("src/main/java/com/videostudio/app/ui/HomeScreen.kt").readText().contains("RestoreKeysCard()"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/MediaFinder.kt").readText().contains("https://image.pollinations.ai/prompt/"))
    }

    @Test fun noKeyFreeAisKeepRunningAfterReinstall() {
        // 3.46, owner: "after reinstall the free AI is totally not working; focus on the models that need no key".
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue(ai.contains("fun answerText(") && ai.contains("\"reasoning_content\", \"reasoning\""))
        assertTrue(ai.contains("internal fun busyFrom(") && ai.contains("SHORT_WAIT_MS"))
        assertTrue(ai.contains("val NO_KEY_ORDER = listOf(\"pollinations\", \"kilo\", \"ovh\", \"llm7\", \"opencode\", \"openrouter\", \"aihorde\")"))
        assertTrue(File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText().contains("BackupAi.soonestReadyInMs(usable)"))
    }

    @Test fun scriptsWithNoKeysUseTheCompactPlaybook() {
        // 3.47, owner: "it is stuck in script generation; focus on free AI scripts, good quality".
        val pr = File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText()
        assertTrue(pr.contains("fun scriptLite(") && pr.contains("const val LITE_MAX_CHARS = 15_000"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Gemini.kt").readText().contains("object JsonRepair"))
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue(ai.contains("var ask = if (noKey(p)) lite else prompt") && ai.contains("code == 413 -> throw TooLong()"))
        assertTrue(File("src/test/java/com/videostudio/app/LiveNoKeyTest.kt").exists())
    }

    @Test fun scriptEngineIsLocked() {
        // 3.48, owner: "always use this way for script generation… so this way don't change further next time".
        assertTrue(File("../../CLAUDE.md").readText().contains("LOCKED script engine (3.47)"))
        val pr = File("src/main/java/com/videostudio/app/ai/Prompts.kt").readText()
        assertTrue(pr.contains("fun scriptLite(") && pr.contains("const val LITE_MAX_CHARS = 15_000") && pr.contains("lite: Boolean = false"))
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue(ai.contains("compact: String? = null") && ai.contains("var ask = if (noKey(p)) lite else prompt"))
        assertTrue(ai.contains("val NO_KEY_ORDER = listOf(\"pollinations\", \"kilo\", \"ovh\", \"llm7\", \"opencode\", \"openrouter\", \"aihorde\")"))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains(".race(prompt, isScript)") && pl.contains("scriptReply(prompt, litePrompt)"))
    }

    @Test fun bestOfThreeFreeScripts() {
        // 3.51, owner chose "Best of 3": the free writers already racing get a short grace and the best-scoring script wins.
        assertTrue(File("../../CLAUDE.md").readText().contains("Best of 3 (3.51"))
        assertTrue(com.videostudio.app.ai.BackupAi.BEST_OF_GRACE_MS in 5_000L..20_000L)
        val ai = File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText()
        assertTrue(ai.contains("fun pickBest(") && ai.contains("waitForOthers(done, running, score)"))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains("compact = lite, bestOf = score).race(prompt, isScript)") && pl.contains("bestOfFor = p"))
    }

    @Test fun everyLogoBufferPacingAndNoCartoonPeople() {
        // 3.48, owner: "all company or AI tools logo which you discuss must be shown", "why is my Buffer not uploading",
        // "a human animation which looks like cartoon and very ugly and not relevant": logos for every named tool (also
        // unknown ones and with no picture check), Buffer paced per platform with re-checks, no cartoon people in 3D.
        assertTrue(com.videostudio.app.ai.BrandSpotter.BRANDS.containsKey("NotebookLM") && com.videostudio.app.ai.BrandSpotter.BRANDS.containsKey("HeyGen"))
        assertTrue(File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText().contains("BrandSpotter.trusted(name, scene.domain)"))
        assertTrue(File("src/main/java/com/videostudio/app/upload/BufferPacer.kt").exists() && File("src/main/java/com/videostudio/app/work/BufferQueue.kt").exists())
        assertTrue(File("src/main/java/com/videostudio/app/work/BackgroundJob.kt").readText().contains("BufferQueue.tick"))
        val s3 = File("src/main/java/com/videostudio/app/render/Scene3D.kt").readText()
        assertTrue(s3.contains("TOPICS.filter { it.first !in CARTOON_PEOPLE }"))
        assertTrue(File("src/main/java/com/videostudio/app/render/ScenePainter.kt").readText().contains("fun spokenAt("))
    }

    @Test fun bufferHandlesTwentyFiveVideosADay() {
        // 3.49, owner: "10, 20, 25 videos per day… this should be the last time I face this issue".
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains("val slot = pacer.reserve(c.service, now)") && pl.contains("dueAt = due"))
        assertTrue(File("src/main/java/com/videostudio/app/upload/BufferPost.kt").readText().contains("put(\"mode\", \"customScheduled\"); put(\"dueAt\", isoTime(dueAt))"))
        val q = File("src/main/java/com/videostudio/app/work/BufferQueue.kt").readText()
        assertTrue(q.contains("fun syncChannels(") && q.contains("fun remap(") && q.contains("const val SCHEDULE_AHEAD = 8"))
        assertTrue(com.videostudio.app.upload.BufferPacer.rule("instagram").perDay >= 25 && com.videostudio.app.upload.BufferPacer.rule("facebook").perDay >= 25)
    }

    @Test fun bufferBoxNeverDisappears() {
        // 3.50, owner: "Buffer same issue 401": with no Buffer channel the Buffer box vanished and only Upload-Post (401) showed.
        val ui = File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText()
        assertTrue(ui.contains("val bufferReady = s.bufferKey.isNotBlank()") && ui.contains("It is my Buffer key: move it to Buffer"))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.contains("val useBuffer = settings.bufferKey.isNotBlank()") && pl.contains("val anyTag = \"post|\${p.id}|any|\""))
        assertTrue(File("src/main/java/com/videostudio/app/work/BufferQueue.kt").readText().contains("it == \"any\" && live.isNotEmpty()"))
    }

    @Test fun ownAiServerFirstAndLiveResearchWithNoKey() {
        // 3.52, owner: "use my GitHub repos (Open WebUI, Harbor, Perplexica, SearXNG…), free AI with up-to-date internet data".
        assertTrue(File("../../CLAUDE.md").readText().contains("Own AI server + live research (3.52"))
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.indexOf("MyServer.provider(settings.myAiUrl") in 1 until pl.indexOf("freeGemini(prompt, json = true, search = false)"))
        assertTrue(pl.contains("WebResearch(settings.searchServerUrl).notes(p.topic)"))
        assertTrue(com.videostudio.app.ai.WebResearch.BUDGET_MS <= 15_000L && com.videostudio.app.ai.MyServer.WAIT_MS <= 75_000L)
    }

    @Test fun noAiDraftIsWrittenByAiBeforeTheVideoAndKilledJobsRest() {
        // 3.53, owner screenshot: "What Is Facebook" stuck on "Needs attention": "Android stopped this job 25 times"
        // and a built-in draft whose "Make the video" could never work.
        val j = File("src/main/java/com/videostudio/app/work/Jobs.kt").readText()
        assertTrue(j.contains("if (needsAiScript(q)) {") && j.contains("pl.writeScript(q, \"\")"))
        assertTrue(j.contains("waitFor = \"rest\"") && !j.contains("|| e.resumes >= MAX_RESUMES) {"))
        assertTrue(File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText().contains("Text(\"Allow background work\")"))
        val p = com.videostudio.app.data.Project(id = "x", topic = "t")
        assertTrue(com.videostudio.app.work.Jobs.needsAiScript(p))
    }

    @Test fun cardsSayWhyAndHaveOneFixButton() {
        // 3.55, owner screenshot: three videos on "Needs attention" with no reason.
        val h = File("src/main/java/com/videostudio/app/ui/HomeScreen.kt").readText()
        assertTrue(h.contains("Pill(CardHelp.WAITING, Accent)") && h.contains("Hint(help.reason)") && h.contains("HelpButton(app, p, help"))
        assertTrue(File("src/main/java/com/videostudio/app/ui/ProjectScreen.kt").readText().contains("HelpButton(app, p, help)"))
    }

    @Test fun smallSlipsNeverStopAVideo() {
        // 3.56, owner screenshots: a missing full stop on the last line kept the video from being made.
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.split("ContentGate.tidy(p)").size == 3)
    }

    @Test fun oneVideoOneTopic() {
        // 3.57, owner: "a video must have only one topic".
        val pl = File("src/main/java/com/videostudio/app/work/Pipeline.kt").readText()
        assertTrue(pl.split("oneTopic(p)").size == 5 && pl.contains("TopicFocus.dropSideStories(p)"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/WebResearch.kt").readText().contains("TopicFocus.best(newsAll, topic)"))
        assertTrue(File("src/main/java/com/videostudio/app/ai/Stock.kt").readText().contains("MediaFinder.minRelevance(query)"))
    }

    @Test fun videosInBangla() {
        // 3.58, owner: "speaking, captions and everything should be in Bengali; everything else same like before".
        val src = File("src/main/java/com/videostudio/app")
        for (f in listOf("AnekBangla-ExtraBold.ttf", "BalooDa2-ExtraBold.ttf", "HindSiliguri-Bold.ttf")) assertTrue(f, File("src/main/assets/fonts/$f").length() > 50_000)
        val pl = File(src, "work/Pipeline.kt").readText()
        assertTrue(pl.contains("banglaGemini(script, dir)") && pl.contains("BanglaVoice.speak(script, id, rate"))
        assertTrue(File(src, "data/Settings.kt").readText().contains("str(\"language\", \"Bangla\")"))
        assertTrue(File(src, "data/SettingsBackup.kt").readText().contains("Migrations.toBangla(prefs(context))"))
        // English stays selectable, first in no list any more but never gone.
        assertTrue("English" in com.videostudio.app.voice.Voices.languages && "Bangla" in com.videostudio.app.voice.Voices.languages)
        // Every fixed label of the inside views has its Bangla word.
        val labels = Regex("callout\\([^\"\n]*\"([^\"]+)\"").findAll(File(src, "render/Explainer3D.kt").readText()).map { it.groupValues[1] }.toSet()
        assertTrue(labels.size > 40)
        assertEquals(emptyList<String>(), labels.filter { it !in com.videostudio.app.ai.Bangla.LABELS })
    }
}
