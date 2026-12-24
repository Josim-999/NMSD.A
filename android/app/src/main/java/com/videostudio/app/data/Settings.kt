package com.videostudio.app.data

import android.content.Context
import android.content.SharedPreferences

/** Everything the user sets up once. Stored only on this phone, in the app's private storage. */
class Settings(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun str(key: String, def: String = ""): String = p.getString(key, def) ?: def
    private fun put(key: String, value: String) = p.edit().putString(key, value).apply()

    var geminiKey: String
        get() = str("gemini_key")
        set(v) { if (v.trim() != str("gemini_key")) { com.videostudio.app.ai.Gemini.forgetQuotas(); com.videostudio.app.ai.Gemini.keyOnFreeTier = null }; put("gemini_key", v.trim()) }

    /**
     * 3.26: free Gemini keys (projects WITHOUT billing in AI Studio: same models, Google Search included, free daily
     * quota), one per line or comma. Used before every other AI; the paid key is only the last resort.
     */
    val geminiFreeKeys: List<String>
        get() = str("gemini_free_keys").split(',', '\n', ' ').map { it.trim() }.filter { it.length > 20 && it != geminiKey }.distinct()
    var geminiFreeKeysText: String
        get() = str("gemini_free_keys")
        set(v) = put("gemini_free_keys", v.trim())
    /** 3.26 (owner's rule): free AIs first, the paid Gemini key only when every free one has failed. */
    var freeFirst: Boolean
        get() = p.getBoolean("free_first", true)
        set(v) = p.edit().putBoolean("free_first", v).apply()

    var scriptModel: String
        get() = str("script_model", "gemini-3.1-flash-lite")
        set(v) = put("script_model", v.trim())

    var researchModel: String
        // 3.54: Gemini Hydrogen is the main model; the old default (3.8 Flash) saved on a phone moves with it.
        get() = str("research_model", com.videostudio.app.ai.Gemini.MAIN_MODEL).let { if (it == com.videostudio.app.ai.Gemini.PREVIOUS_MAIN) com.videostudio.app.ai.Gemini.MAIN_MODEL else it }
        set(v) = put("research_model", v.trim())

    var pexelsKey: String
        get() = str("pexels_key")
        set(v) = put("pexels_key", v.trim())

    // ---- Direct YouTube upload (advanced: your own Google Cloud OAuth client) ----

    var youtubeClientId: String
        get() = str("yt_client_id")
        set(v) = put("yt_client_id", v.trim())

    var youtubeClientSecret: String
        get() = str("yt_client_secret")
        set(v) = put("yt_client_secret", v.trim())

    var youtubeRefreshToken: String
        get() = str("yt_refresh")
        set(v) = put("yt_refresh", v)

    var youtubeAccessToken: String
        get() = str("yt_access")
        set(v) = put("yt_access", v)

    var youtubeAccessExpires: Long
        get() = p.getLong("yt_access_exp", 0L)
        set(v) = p.edit().putLong("yt_access_exp", v).apply()

    var youtubeChannelName: String
        get() = str("yt_channel")
        set(v) = put("yt_channel", v)

    fun signOutYouTube() {
        p.edit().remove("yt_refresh").remove("yt_access").remove("yt_access_exp").remove("yt_channel").apply()
    }

    /** Apps "Post to all" opens, in order. Empty means the main four that are installed. */
    /** 3.28 connected accounts (no keys): the Page and accounts the owner picked, and which ones are signed in. */
    var fbPageName: String get() = str("fb_page_name"); set(v) = put("fb_page_name", v.trim())
    var igAccountName: String get() = str("ig_account_name"); set(v) = put("ig_account_name", v.trim())
    var tiktokName: String get() = str("tiktok_name"); set(v) = put("tiktok_name", v.trim())
    /** Instagram is posted from the Facebook Page in Meta Business Suite (business account), not separately. */
    var igViaPage: Boolean get() = p.getBoolean("ig_via_page", false); set(v) = p.edit().putBoolean("ig_via_page", v).apply()
    var connectedAccounts: Set<String>
        get() = str("connected_accounts").split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        set(v) = put("connected_accounts", v.joinToString(","))

    /** 3.28 auto-post (Upload-Post: one key, one-click sign-in per network, no developer account). */
    var autoPostKey: String get() = str("autopost_key"); set(v) = put("autopost_key", v.trim())
    var autoPostProfile: String get() = str("autopost_profile", "videostudio"); set(v) = put("autopost_profile", v.trim().ifBlank { "videostudio" })
    var autoPostPageId: String get() = str("autopost_page_id"); set(v) = put("autopost_page_id", v.trim())
    var autoPostPageName: String get() = str("autopost_page_name"); set(v) = put("autopost_page_name", v.trim())
    var autoPostPlatforms: List<String>
        get() = str("autopost_platforms", "youtube,instagram,facebook,tiktok").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = put("autopost_platforms", v.joinToString(","))

    fun lastAutoPost(projectId: String) = str("autopost_last_$projectId")
    fun setLastAutoPost(projectId: String, text: String) = put("autopost_last_$projectId", text)

    var postTargets: List<String>
        get() = str("post_targets").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = put("post_targets", v.joinToString(","))

    // ---- Voice, look and publishing defaults ----

    var voice: String
        get() = str("voice", "en-US-AndrewNeural")
        set(v) = put("voice", v)

    var voiceRate: String
        get() = str("voice_rate", "+0%")
        set(v) = put("voice_rate", v)

    var language: String
        get() = str("language", "English")
        set(v) = put("language", v)

    var seriesName: String
        get() = str("series_name")
        set(v) = put("series_name", v)

    var seriesPromise: String
        get() = str("series_promise", "One surprising idea, explained in under a minute.")
        set(v) = put("series_promise", v)

    var palette: String
        get() = str("palette", "auto")
        set(v) = put("palette", v)

    var quality: String
        get() = str("quality", "1080")
        set(v) = put("quality", v)

    /** 60 frames a second: smoother motion graphics, about twice the render time. */
    var smooth60: Boolean
        get() = p.getBoolean("fps60", false)
        set(v) = p.edit().putBoolean("fps60", v).apply()

    /** Soft background music made on the phone, ducked under the voice. */
    var music: Boolean
        get() = p.getBoolean("music", true)
        set(v) = p.edit().putBoolean("music", v).apply()

    /** Whoosh on scene changes. */
    var soundEffects: Boolean
        get() = p.getBoolean("sfx", true)
        set(v) = p.edit().putBoolean("sfx", v).apply()

    /** Style of the previous video, so the next one looks different. */
    var lastStyle: Int
        get() = p.getInt("last_style", -1)
        set(v) = p.edit().putInt("last_style", v).apply()

    var defaultHashtags: String
        get() = str("hashtags", "ai shorts learnai tech")
        set(v) = put("hashtags", v)

    var aiLabel: Boolean
        get() = p.getBoolean("ai_label", true)
        set(v) = p.edit().putBoolean("ai_label", v).apply()

    var aiLabelText: String
        get() = str("ai_label_text", "Made with AI tools (script and voice). Facts are sourced below.")
        set(v) = put("ai_label_text", v)

    var defaultVisibility: String
        get() = str("visibility", "private")
        set(v) = put("visibility", v)

    /** Try every free model on the key (Gemini Flash, then Gemma) when the usual ones run out. */
    var autoSwitchModels: Boolean
        get() = p.getBoolean("auto_switch_models", true)
        set(v) = p.edit().putBoolean("auto_switch_models", v).apply()

    /** Free Pixabay key (optional): HD photos and vertical stock video. */
    var pixabayKey: String
        get() = str("pixabay_key", "")
        set(v) = put("pixabay_key", v.trim())

    /** 3.31: the owner's own Buffer API key (publish.buffer.com -> Settings -> API). Kept only on this phone. */
    var bufferKey: String
        get() = str("buffer_key", "")
        set(v) = put("buffer_key", v.trim())

    var bufferOrgId: String
        get() = str("buffer_org", "")
        set(v) = put("buffer_org", v)

    /** 3.31: the Buffer channels found by Check: "id|service|type|name" per line. */
    var bufferChannels: List<com.videostudio.app.upload.BufferPost.Channel>
        get() = str("buffer_channels", "").lines().mapNotNull { l -> l.split("|", limit = 4).takeIf { it.size == 4 }?.let { com.videostudio.app.upload.BufferPost.Channel(it[0], it[3], it[1], it[2]) } }
        set(v) = put("buffer_channels", v.joinToString("\n") { "${it.id}|${it.service}|${it.type}|${it.name.replace("\n", " ")}" })

    /** 3.48: per-network posting history and blocks (BufferPacer), so posts are spaced out. */
    var bufferPacing: String
        get() = str("buffer_pacing", "")
        set(v) = put("buffer_pacing", v)

    /** 3.48: posts waiting their turn or a re-check: "post|projectId|channelId|addedAt" / "check|projectId|channelId|postId|at|tries". */
    var bufferPending: List<String>
        get() = str("buffer_pending", "").lines().filter { it.isNotBlank() }
        set(v) = put("buffer_pending", v.distinct().joinToString("\n"))

    /** 3.48: every channel id ever seen in Buffer, so a newly connected channel (e.g. Instagram) is ticked by itself. */
    var bufferKnown: List<String>
        get() = str("buffer_known", "").split(",").filter { it.isNotBlank() }
        set(v) = put("buffer_known", v.distinct().joinToString(","))

    /** 3.48: a channel Buffer says must be reconnected (shown on the video's upload status). */
    var bufferNotice: String
        get() = str("buffer_notice", "")
        set(v) = put("buffer_notice", v)

    /** 3.31: the channel ids the one-tap upload posts to (all found channels by default). */
    var bufferChosen: List<String>
        get() = str("buffer_chosen", "").split(",").filter { it.isNotBlank() }
        set(v) = put("buffer_chosen", v.joinToString(","))

    /** 3.30: YouTube title, description and subtitles in other languages (viewers pick theirs). On by default. */
    var multiLanguage: Boolean
        get() = p.getBoolean("multi_language", true)
        set(v) = p.edit().putBoolean("multi_language", v).apply()

    /** 3.30: the languages (codes from Translate.LANGUAGES), most important first. */
    var languages: List<String>
        // 3.36: Hindi, Bangla, Spanish, French and Portuguese are always there, first.
        get() = com.videostudio.app.ai.Translate.withFive(str("languages", com.videostudio.app.ai.Translate.DEFAULT.joinToString(",")).split(",").map { it.trim() })
        set(v) = put("languages", v.filter { it in com.videostudio.app.ai.Translate.LANGUAGES }.distinct().joinToString(","))

    /** 3.36: the video's voice in the five languages (natural voices, ready to add as YouTube audio tracks). On by default. */
    var dubVoices: Boolean
        get() = p.getBoolean("dub_voices", true)
        set(v) = p.edit().putBoolean("dub_voices", v).apply()

    /** 3.36: videos posted to YouTube through Buffer still waiting for their languages ("id:firstTryMs"). */
    var languagesPending: List<String>
        get() = str("languages_pending", "").split(",").filter { it.isNotBlank() }
        set(v) = put("languages_pending", v.distinctBy { it.substringBefore(':') }.joinToString(","))

    /** 3.30: how many of them also get a subtitle track (each costs 400 of YouTube's 10,000 daily API units). */
    var subtitleTracks: Int
        get() = p.getInt("subtitle_tracks", 5).coerceAtLeast(5) // 3.36: the five languages always get theirs
        set(v) = p.edit().putInt("subtitle_tracks", v.coerceIn(0, 15)).apply()

    /** Time zone of the audience for scheduled posts (IANA id). */
    var scheduleZone: String
        get() = str("schedule_zone", "America/New_York")
        set(v) = put("schedule_zone", v)

    /** Last chosen posting time, minutes after midnight in [scheduleZone]. */
    var scheduleMinutes: Int
        get() = p.getInt("schedule_minutes", 19 * 60)
        set(v) = p.edit().putInt("schedule_minutes", v).apply()

    // Backup AI for scripts when Gemini's free quota is used up (all optional, all free).
    var groqKey: String
        get() = str("groq_key", "")
        set(v) = put("groq_key", v.trim())
    var openRouterKey: String
        get() = str("openrouter_key", "")
        set(v) = put("openrouter_key", v.trim())
    var mistralKey: String
        get() = str("mistral_key", "")
        set(v) = put("mistral_key", v.trim())
    var nvidiaKey: String
        get() = str("nvidia_key", "")
        set(v) = put("nvidia_key", v.trim())
    /** 3.52: the owner's own OpenAI-compatible AI server (Open WebUI, Ollama, LiteLLM…); it writes first when set. */
    var myAiUrl: String
        get() = str("my_ai_url", "")
        set(v) = put("my_ai_url", v.trim())
    var myAiKey: String
        get() = str("my_ai_key", "")
        set(v) = put("my_ai_key", v.trim())
    var myAiModel: String
        get() = str("my_ai_model", "")
        set(v) = put("my_ai_model", v.trim())
    /** 3.52: the owner's own SearXNG server (optional) for live research. */
    var searchServerUrl: String
        get() = str("search_server_url", "")
        set(v) = put("search_server_url", v.trim())
    /** 3.52: live internet research with no key (Google News, Wikipedia, Hacker News, page reader). On by default. */
    var liveResearch: Boolean
        get() = p.getBoolean("live_research", true)
        set(v) = p.edit().putBoolean("live_research", v).apply()
    /** A keyless public AI as the very last resort. */
    var keylessBackup: Boolean
        get() = p.getBoolean("keyless_backup", true)
        set(v) = p.edit().putBoolean("keyless_backup", v).apply()

    var zaiKey: String
        get() = str("zai_key", "")
        set(v) = put("zai_key", v.trim())
    var alibabaKey: String
        get() = str("alibaba_key", "")
        set(v) = put("alibaba_key", v.trim())
    var siliconFlowKey: String
        get() = str("siliconflow_key", "")
        set(v) = put("siliconflow_key", v.trim())
    var cloudflareAccount: String
        get() = str("cloudflare_account", "")
        set(v) = put("cloudflare_account", v.trim())
    var cloudflareToken: String
        get() = str("cloudflare_token", "")
        set(v) = put("cloudflare_token", v.trim())
    var pollinationsKey: String
        get() = str("pollinations_key", "")
        set(v) = put("pollinations_key", v.trim())
    // 3.23: more free script writers (awesome-free-llm-apis list).
    var llm7Key: String get() = str("llm7_key", ""); set(v) = put("llm7_key", v.trim())
    var modelScopeKey: String get() = str("modelscope_key", ""); set(v) = put("modelscope_key", v.trim())
    var openCodeKey: String get() = str("opencode_key", ""); set(v) = put("opencode_key", v.trim())
    var kiloKey: String get() = str("kilo_key", ""); set(v) = put("kilo_key", v.trim())
    var gonkaKey: String get() = str("gonka_key", ""); set(v) = put("gonka_key", v.trim())
    var ollamaKey: String get() = str("ollama_key", ""); set(v) = put("ollama_key", v.trim())
    var cohereKey: String get() = str("cohere_key", ""); set(v) = put("cohere_key", v.trim())
    var agnesKey: String get() = str("agnes_key", ""); set(v) = put("agnes_key", v.trim())
    var chutesKey: String get() = str("chutes_key", ""); set(v) = put("chutes_key", v.trim())
    var glhfKey: String get() = str("glhf_key", ""); set(v) = put("glhf_key", v.trim())
    var xaiKey: String get() = str("xai_key", ""); set(v) = put("xai_key", v.trim())
    var ovhKey: String get() = str("ovh_key", ""); set(v) = put("ovh_key", v.trim())
    var cerebrasKey: String get() = str("cerebras_key", ""); set(v) = put("cerebras_key", v.trim())
    var sambanovaKey: String get() = str("sambanova_key", ""); set(v) = put("sambanova_key", v.trim())
    var huggingfaceKey: String get() = str("huggingface_key", ""); set(v) = put("huggingface_key", v.trim())
    var githubModelsKey: String get() = str("github_models_key", ""); set(v) = put("github_models_key", v.trim())
    var scalewayKey: String get() = str("scaleway_key", ""); set(v) = put("scaleway_key", v.trim())

    fun aiKeys() = com.videostudio.app.ai.BackupAi.Keys(
        zai = zaiKey, nvidia = nvidiaKey, groq = groqKey, alibaba = alibabaKey, mistral = mistralKey,
        openRouter = openRouterKey, siliconFlow = siliconFlowKey, cloudflareAccount = cloudflareAccount,
        cloudflareToken = cloudflareToken, pollinations = pollinationsKey, keyless = keylessBackup,
        llm7 = llm7Key, modelScope = modelScopeKey, openCode = openCodeKey, kilo = kiloKey, gonka = gonkaKey, ollama = ollamaKey,
        cohere = cohereKey, agnes = agnesKey, chutes = chutesKey, glhf = glhfKey, xai = xaiKey, ovh = ovhKey,
        cerebras = cerebrasKey, sambanova = sambanovaKey, huggingface = huggingfaceKey, github = githubModelsKey, scaleway = scalewayKey,
    )

    /** "mix" (all looks), "glass" (liquid glass only) or "classic" (dark looks only). */
    var lookMode: String
        get() = str("look_mode", "mix")
        set(v) = put("look_mode", v)

    /** Graphics animate at 12 fps (handmade documentary feel); the Paper look always does. */
    /** 3.22: real, free 3D-rendered animation clips in the bottom half (Pixabay/Pexels with free keys), checked by Gemini. */
    var stageClips: Boolean
        get() = p.getBoolean("stage_clips", true)
        set(v) = p.edit().putBoolean("stage_clips", v).apply()

    /** 3.44: pixel bursts, hook shot moves and film finishes (SkillFx); on by default. */
    var skillFx: Boolean
        get() = p.getBoolean("skillFx", true)
        set(v) = p.edit().putBoolean("skillFx", v).apply()
    var stutter12: Boolean
        get() = p.getBoolean("stutter12", false)
        set(v) = p.edit().putBoolean("stutter12", v).apply()

    /** Expressive Gemini voice (falls back to the Microsoft voice). */
    var expressiveVoice: Boolean
        get() {
            // 3.21: the owner wants only natural human voices, so the natural Gemini voice is on for everyone once.
            if (!p.getBoolean("natural_voice_v321", false)) p.edit().putBoolean("expressive_voice", true).putBoolean("natural_voice_v321", true).apply()
            return p.getBoolean("expressive_voice", true)
        }
        set(v) = p.edit().putBoolean("expressive_voice", v).apply()

    var expressiveVoiceName: String
        get() = str("expressive_voice_name", "Puck")
        set(v) = put("expressive_voice_name", v)

    /** The looks of the last videos, newest first (so no look repeats soon). */
    var styleHistory: List<Int>
        get() = str("style_history", "").split(',').mapNotNull { it.trim().toIntOrNull() }
        set(v) = put("style_history", v.take(16).joinToString(","))

    /** 3.24: the 3D looks (material, camera, stage, entrance) of the last videos, newest first; never repeated soon. */
    var stageHistory: List<String>
        get() = str("stage_history", "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = put("stage_history", v.take(240).joinToString(","))

    /** The colour palettes of the last videos, newest first. */
    var paletteHistory: List<String>
        get() = str("palette_history", "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = put("palette_history", v.take(8).joinToString(","))

    /** The motion plans (motif:caption) of the last videos, newest first. */
    var motionHistory: List<String>
        get() = str("motion_history", "").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        set(v) = put("motion_history", v.take(10).joinToString(","))

    /** Premium script studio: the user's own Anthropic key (paid per use). */
    var anthropicKey: String
        get() = str("anthropic_key", "")
        set(v) = put("anthropic_key", v.trim())

    /** Use the premium studio (research, writer, editor) when a key is set. */
    var premiumScript: Boolean
        get() = str("premium_script", "true") == "true"
        set(v) = put("premium_script", v.toString())

    var premiumModel: String
        get() = str("premium_model", com.videostudio.app.ai.ClaudeStudio.DEFAULT_MODEL)
        set(v) = put("premium_model", v)

    /** Talking scenes get a matching picture or clip behind the words. */
    var backdrops: Boolean
        get() = str("backdrops", "true") == "true"
        set(v) = put("backdrops", v.toString())

    /** Render on the graphics chip (Android 10+); falls back to the CPU by itself. */
    var gpuRender: Boolean
        get() = str("gpu_render", "true") == "true"
        set(v) = put("gpu_render", v.toString())

    /** New videos go straight from the script to the finished video. */
    /** 3.31: every topic and title ever made, newest first (kept when a project is deleted), so no topic is made twice. */
    val usedTopics: List<String>
        get() = str("used_topics").split('\n').map { it.trim() }.filter { it.isNotBlank() }
    fun addUsedTopic(topic: String) {
        val t = topic.replace('\n', ' ').trim(); if (t.isBlank()) return
        put("used_topics", (listOf(t) + usedTopics.filter { !it.equals(t, ignoreCase = true) }).take(1000).joinToString("\n"))
    }

    /** 3.32: free cloud copy of every video (GitHub Actions in the owner's own repository). Token stays on the phone. */
    var cloudToken: String get() = str("cloud_token"); set(v) = put("cloud_token", v.trim())
    var cloudRepo: String get() = str("cloud_repo"); set(v) = put("cloud_repo", v)
    var cloudBranch: String get() = str("cloud_branch", "main"); set(v) = put("cloud_branch", v)
    var cloudLast: String get() = str("cloud_last"); set(v) = put("cloud_last", v)
    var cloudOn: Boolean
        get() = p.getBoolean("cloud_on", false)
        set(v) = p.edit().putBoolean("cloud_on", v).apply()

    data class CloudJob(val projectId: String, val jobId: String, val sentAt: Long)
    val cloudJobs: List<CloudJob>
        get() = str("cloud_jobs").split('\n').mapNotNull { l -> l.split('|').takeIf { it.size == 3 }?.let { CloudJob(it[0], it[1], it[2].toLongOrNull() ?: 0L) } }
    @Synchronized fun addCloudJob(j: CloudJob) = put("cloud_jobs", (cloudJobs.filter { it.projectId != j.projectId } + j).joinToString("\n") { "${it.projectId}|${it.jobId}|${it.sentAt}" })
    @Synchronized fun removeCloudJob(jobId: String) = put("cloud_jobs", cloudJobs.filter { it.jobId != jobId }.joinToString("\n") { "${it.projectId}|${it.jobId}|${it.sentAt}" })

    /**
     * 3.35: the zero-setup free cloud (no token, nothing to set up): every new video is also sent, encrypted, to the
     * always-on free cloud worker the moment it starts, and the finished video comes home by itself.
     */
    var freeCloudOn: Boolean
        get() = p.getBoolean("cloud_free_on", true)
        set(v) = p.edit().putBoolean("cloud_free_on", v).apply()
    /** 3.35: free-cloud jobs in flight, as a JSON array (see FreeCloud.Job). Never sent anywhere. */
    var freeCloudJobs: String get() = str("cloud_free_jobs", "[]"); set(v) = p.edit().putString("cloud_free_jobs", v).commit().let { }
    var freeCloudLast: String get() = str("cloud_free_last"); set(v) = put("cloud_free_last", v)

    /** 3.32: the one-time "let Video Studio work in the background" question was shown. */
    var askedBattery: Boolean
        get() = p.getBoolean("asked_battery", false)
        set(v) = p.edit().putBoolean("asked_battery", v).apply()

    var autoMake: Boolean
        get() = str("auto_make", "true") == "true"
        set(v) = put("auto_make", v.toString())

    /** Set while a GPU render runs; still set at the next render means the app was killed by it. */
    var gpuAttempt: Boolean
        get() = str("gpu_attempt", "false") == "true"
        set(v) = put("gpu_attempt", v.toString())

    /** Gemini premium studio (Pro models on the Gemini key) writes the scripts. */
    var geminiPremium: Boolean
        get() = str("gemini_premium", "true") == "true"
        set(v) = put("gemini_premium", v.toString())

    /** Gemini looks at every picture and clip before it is used. */
    var checkPictures: Boolean
        get() = str("check_pictures", "true") == "true"
        set(v) = put("check_pictures", v.toString())

    /** 3D split screen: "mix" (every other video), "always" or "off". */
    var split3dMode: String
        get() {
            // 3.16: the owner wants 3D in every video; the old "every other video" default moves to "always" once.
            if (str("split3d_v316").isEmpty()) { if (str("split3d_mode") == "mix") put("split3d_mode", "always"); put("split3d_v316", "1") }
            return str("split3d_mode", "always")
        }
        set(v) = put("split3d_mode", v)
}
