package com.videostudio.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videostudio.app.App
import com.videostudio.app.upload.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(app: App, onBack: () -> Unit) {
    val s = app.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    fun open(url: String) = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text("Settings", fontWeight = FontWeight.Black) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
    ) { pad ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(pad)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // 3.45: keys built into this APK come back by themselves after a reinstall or on another phone.
            val builtIn = remember { com.videostudio.app.data.BundledKeys.count(ctx) }
            if (builtIn > 0) Hint("🔑 $builtIn keys built into this app version: they load by themselves after a reinstall or on another phone. Keep this APK private.")
            RestoreKeysCard(alwaysShow = true) // 3.37: keys and settings survive a reinstall
            PreviousVersionsCard() // 3.43: take back an update — reinstall an earlier version
            Section("Posting") {
                Hint(
                    "Post to all uses the apps on this phone (TikTok, Instagram, YouTube, Facebook, X, Threads, LinkedIn, WhatsApp). " +
                        "You are already signed in there, so there is nothing to connect and no keys. Pick the apps on each video's Video & upload tab."
                )
            }

            // 3.32 (owner): every video finishes by itself, even if the app is minimised, closed or killed.
            Section("Finish videos in the background (always on)") {
                Hint("Every video you start is saved the moment it starts. If Android stops the app (minimised, swiped away, battery saver), the job starts again by itself within minutes, and whenever you open the app.")
                var exempt by remember { mutableStateOf(com.videostudio.app.work.BatteryHelp.exempt(ctx)) }
                if (!exempt) {
                    Hint("One more step makes it fully reliable: allow Video Studio to run in the background (Android asks once).")
                    OutlinedButton(onClick = {
                        runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName))) }
                            .onFailure { runCatching { ctx.startActivity(Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
                        exempt = true
                    }) { Text("Allow background work") }
                } else Hint("Background work: allowed.")
            }

            // 3.35: the zero-setup free cloud (nothing to set up): videos finish even when the phone is offline or the app is closed.
            Section("Free cloud: videos finish even when your phone is offline") {
                var freeOn by remember { mutableStateOf(s.freeCloudOn) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = freeOn, onCheckedChange = { freeOn = it; s.freeCloudOn = it })
                    Spacer(Modifier.width(8.dp)); Text("Also make every new video on the free cloud")
                }
                Hint("Nothing to set up. The moment a video starts, it is also sent (encrypted) to an always-on free cloud phone that writes, voices and renders it. Go offline, minimise or close the app: the finished video comes back by itself when the phone is online again. Whichever finishes first wins. Social sign-ins are never sent.")
                if (s.freeCloudLast.isNotBlank()) Hint(s.freeCloudLast)
                val freeScope = rememberCoroutineScope()
                var freeStatus by remember { mutableStateOf("") }
                val inFlight = com.videostudio.app.cloud.FreeCloud.jobs(ctx).size
                if (inFlight > 0) TextButton(onClick = {
                    freeScope.launch {
                        val n = withContext(Dispatchers.IO) { runCatching { com.videostudio.app.cloud.FreeCloud.tick(ctx) }.getOrDefault(0) }
                        freeStatus = if (n > 0) "$n video(s) came back from the free cloud." else "Still being made in the free cloud ($inFlight). ${s.freeCloudLast}"
                    }
                }) { Text("Check the free cloud now") }
                if (freeStatus.isNotBlank()) Hint(freeStatus)
            }

            Section("Cloud: a free virtual phone also makes every video") {
                Hint("Even if this phone kills the app, the same video is made on a free virtual Android phone in your own GitHub (GitHub Actions: free and unlimited for public repositories) and comes back to this app by itself. Your AI keys go only as an encrypted GitHub secret; YouTube, Buffer and other sign-ins never leave this phone.")
                var token by remember { mutableStateOf(s.cloudToken) }
                var on by remember { mutableStateOf(s.cloudOn) }
                var status by remember { mutableStateOf(if (s.cloudRepo.isNotBlank()) "Ready: github.com/${s.cloudRepo}" else "") }
                if (s.cloudRepo.isBlank()) Hint("One-time setup, about 1 minute:\n1. Open GitHub's token page (sign in or make a free account), tap Generate token at the bottom, copy it.\n2. Paste it below and tap Set up.")
                TextButton(onClick = { open(com.videostudio.app.cloud.CloudMake.TOKEN_PAGE) }) { Text("1. Get my GitHub token") }
                OutlinedTextField(value = token, onValueChange = { token = it.trim() }, label = { Text("2. GitHub token") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedButton(enabled = token.isNotBlank(), onClick = {
                    status = "Setting up your free cloud…"
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { com.videostudio.app.cloud.CloudMake.setup(s, token) } }
                        r.onSuccess { on = true; status = "Ready: github.com/$it. Every video is now also made in the cloud." }
                            .onFailure { status = it.message ?: "Could not set up the cloud." }
                    }
                }) { Text(if (s.cloudRepo.isBlank()) "3. Set up" else "Set up again") }
                if (status.isNotBlank()) Hint(status)
                if (s.cloudRepo.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = on, onCheckedChange = { on = it; s.cloudOn = it })
                        Spacer(Modifier.width(8.dp)); Text("Also make every video in the cloud")
                    }
                    if (s.cloudLast.isNotBlank()) Hint(s.cloudLast)
                    if (s.cloudJobs.isNotEmpty()) TextButton(onClick = {
                        scope.launch {
                            val n = withContext(Dispatchers.IO) { runCatching { com.videostudio.app.cloud.CloudMake.collect(ctx) }.getOrDefault(0) }
                            status = if (n > 0) "$n video(s) came back from the cloud." else "Still being made in the cloud (${s.cloudJobs.size})."
                        }
                    }) { Text("Check the cloud now") }
                }
            }

            // 3.28: automatic upload like posting services (Upload-Post is the approved app; no developer account).
            Section("Auto-post: upload directly (one key, one-click sign-in)") {
                Hint("Like Buffer or Metricool: Upload-Post is already approved by Meta and TikTok, so you need no developer account. Make a free Upload-Post account (10 uploads a month free), copy your API key here, then tap Connect accounts and sign in to Instagram, Facebook and TikTok with one click each. Pick your Facebook Page below; videos go to the Page.")
                TextButton(onClick = { open(com.videostudio.app.upload.AutoPost.SIGNUP) }) { Text("Make a free Upload-Post account") }
                SecretField("Upload-Post API key", s.autoPostKey) { s.autoPostKey = it }
                val scope = rememberCoroutineScope()
                var status by remember { mutableStateOf("") }
                var pages by remember { mutableStateOf<List<com.videostudio.app.upload.AutoPost.Page>>(emptyList()) }
                var pageId by remember { mutableStateOf(s.autoPostPageId) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = s.autoPostKey.isNotBlank(), onClick = {
                        status = "Opening the sign-in page…"
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { com.videostudio.app.upload.AutoPost(s.autoPostKey).connectUrl(s.autoPostProfile) } }
                            r.onSuccess { open(it); status = "Sign in to Instagram, Facebook and TikTok there, then come back and tap Check." }
                                .onFailure { status = it.message ?: "Could not open the sign-in page." }
                        }
                    }) { Text("Connect accounts") }
                    TextButton(enabled = s.autoPostKey.isNotBlank(), onClick = {
                        status = "Checking…"
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching {
                                val ap = com.videostudio.app.upload.AutoPost(s.autoPostKey)
                                ap.connected(s.autoPostProfile) to runCatching { ap.facebookPages(s.autoPostProfile) }.getOrDefault(emptyList())
                            } }
                            r.onSuccess { (c, p) -> pages = p; status = if (c.isEmpty()) "No account connected yet." else "Connected: " + c.joinToString { com.videostudio.app.upload.AutoPost.name(it) } }
                                .onFailure { status = it.message ?: "Could not check." }
                        }
                    }) { Text("Check") }
                }
                if (status.isNotBlank()) Hint(status)
                if (s.autoPostPageName.isNotBlank()) Hint("Facebook Page: ${s.autoPostPageName}")
                if (pages.isNotEmpty()) {
                    Text("Choose your Facebook Page", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    for (pg in pages) Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = pageId == pg.id, onClick = { pageId = pg.id; s.autoPostPageId = pg.id; s.autoPostPageName = pg.name })
                        Text(pg.name.ifBlank { pg.id }, fontSize = 14.sp)
                    }
                }
                var plats by remember { mutableStateOf(s.autoPostPlatforms.toSet()) }
                Text("Post to", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (pl in com.videostudio.app.upload.AutoPost.PLATFORMS) FilterChip(selected = pl in plats, onClick = {
                        plats = if (pl in plats) plats - pl else plats + pl; s.autoPostPlatforms = com.videostudio.app.upload.AutoPost.PLATFORMS.filter { it in plats }
                    }, label = { Text(com.videostudio.app.upload.AutoPost.name(pl)) })
                }
            }

            // 3.28: connect Instagram, the Facebook PAGE and TikTok once (no keys, no passwords shared with anyone).
            Section("Connected accounts") {
                Hint("Sign in once in each official app, then pick your Page. Post to all sends the finished video and caption straight into each one; you only tap Post. Your passwords stay in those apps.")
                var connected by remember { mutableStateOf(s.connectedAccounts) }
                @Composable
                fun AccountCard(key: String, title: String, what: String, extra: @Composable () -> Unit) {
                    val installed = com.videostudio.app.upload.Share.isInstalled(ctx, key)
                    val on = key in connected && installed
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(when { on -> "Connected ✓"; installed -> "Not signed in"; else -> "App not installed" }, fontSize = 12.sp, color = if (on) Good else Muted)
                    }
                    Hint(what)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { com.videostudio.app.upload.Share.openApp(ctx, key) }) { Text(if (installed) "Sign in" else "Install") }
                        if (installed) TextButton(onClick = {
                            connected = if (on) connected - key else connected + key; s.connectedAccounts = connected
                        }) { Text(if (on) "Disconnect" else "I'm signed in") }
                    }
                    extra()
                }
                AccountCard("facebook_page", "Facebook Page", "Uses Meta Business Suite: sign in with Facebook, then tap the name at the top and choose your Page. Videos go to the Page, not your personal profile.") {
                    var page by remember { mutableStateOf(s.fbPageName) }
                    PlainField("Your Facebook Page name", page) { page = it; s.fbPageName = it }
                    TextButton(onClick = { com.videostudio.app.upload.Share.openApp(ctx, "facebook_page") }) { Text("Choose Page") }
                }
                AccountCard("instagram", "Instagram", "Sign in in the Instagram app. With several accounts, switch to the one you post to (tap your name at the top of your profile).") {
                    var ig by remember { mutableStateOf(s.igAccountName) }
                    PlainField("Your Instagram account (@name)", ig) { ig = it; s.igAccountName = it }
                    var viaPage by remember { mutableStateOf(s.igViaPage) }
                    ToggleRow("Post Instagram from my Facebook Page", "For an Instagram business account linked to your Page: Business Suite posts to both at once, so Instagram is not opened separately.", viaPage) { viaPage = it; s.igViaPage = it }
                }
                AccountCard("tiktok", "TikTok", "Sign in in the TikTok app. With several accounts, switch to the one you post to (profile → your name at the top).") {
                    var tt by remember { mutableStateOf(s.tiktokName) }
                    PlainField("Your TikTok account (@name)", tt) { tt = it; s.tiktokName = it }
                }
            }

            Section("Premium script studio (best quality, paid)") {
                Hint("Claude researches the live web for the newest facts, writes the script, then edits and fact-checks it line by line. Paid per script with your own Anthropic key (about US\$0.45 with Opus 5.5, \$0.25 with Sonnet 5.5). If it fails or has no credit, the free writers below take over.")
                TextButton(onClick = { open("https://platform.claude.com/settings/keys") }) { Text("Get an Anthropic API key") }
                SecretField("Anthropic API key", s.anthropicKey) { s.anthropicKey = it }
                Spacer(Modifier.height(6.dp))
                var premium by remember { mutableStateOf(s.premiumScript) }
                ToggleRow("Use the premium studio", "When on and a key is set, every script uses live research, writer and editor passes.", premium) { premium = it; s.premiumScript = it }
                var model by remember { mutableStateOf(s.premiumModel) }
                for ((id, label) in com.videostudio.app.ai.ClaudeStudio.MODELS) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = model == id, onClick = { model = id; s.premiumModel = id })
                        Text(label, fontSize = 14.sp)
                    }
                }
            }

            Section("Gemini (research and script)") {
                var gp by remember { mutableStateOf(s.geminiPremium) }
                if (com.videostudio.app.ai.Gemini.keyOnFreeTier == true) {
                    Text(com.videostudio.app.ai.Gemini.BILLING_HELP, color = Color(0xFFFF6B6B), fontSize = 13.sp)
                    TextButton(onClick = { open("https://aistudio.google.com/apikey") }) { Text("Set up billing for my key") }
                }
                ToggleRow("Gemini premium scripts (recommended)", "The best Gemini Pro model on your key writes every script in three passes: live Google Search research, the writer, then an editor and fact-checker. Turn on billing for your key at aistudio.google.com for full use; Gemini Flash is the backup. No video is ever made from the built-in (non-AI) writer.", gp) { gp = it; s.geminiPremium = it }
                var cp by remember { mutableStateOf(s.checkPictures) }
                ToggleRow("Check every picture with Gemini", "Before a picture or clip goes into the video, Gemini looks at it and throws it away if it does not show what the scene is about.", cp) { cp = it; s.checkPictures = it }
                Spacer(Modifier.height(6.dp))
                Hint("Free key: aistudio.google.com/apikey → Create API key. Paste it here.")
                TextButton(onClick = { open("https://aistudio.google.com/apikey") }) { Text("Open Google AI Studio") }
                SecretField("Gemini API key", s.geminiKey) { s.geminiKey = it }
                // 3.26: free Gemini keys first, paid key last.
                Spacer(Modifier.height(8.dp))
                Text("Free Gemini keys (used first, cost nothing)", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Hint("In aistudio.google.com/apikey choose \"Create API key\" in a NEW project and do NOT turn on billing: same Gemini models and Google Search, free every day. Add one per Google account (one per line); the app rotates them.")
                TextButton(onClick = { open("https://aistudio.google.com/apikey") }) { Text("Make a free Gemini key") }
                var freeKeys by remember { mutableStateOf(s.geminiFreeKeysText) }
                OutlinedTextField(value = freeKeys, onValueChange = { freeKeys = it; s.geminiFreeKeysText = it }, label = { Text("Free Gemini keys (one per line)") }, modifier = Modifier.fillMaxWidth(), minLines = 2)
                var freeFirst by remember { mutableStateOf(s.freeFirst) }
                ToggleRow("Free AIs first (save credit)", "Scripts are written by free Gemini keys and the free AIs below first; your paid Gemini key is used only when all of them fail, so scripts never stop.", freeFirst) { freeFirst = it; s.freeFirst = it }
                // One tiny request to the best Pro model: shows whether Gemini premium works with this key.
                var testing by remember { mutableStateOf(false) }
                var testResult by remember { mutableStateOf("") }
                var testOk by remember { mutableStateOf(false) }
                TextButton(enabled = !testing && s.geminiKey.isNotBlank(), onClick = {
                    testing = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { com.videostudio.app.ai.Gemini(s.geminiKey).test(listOf(s.researchModel, s.scriptModel)) }
                        testResult = r.message; testOk = r.ok; testing = false
                    }
                }) { Text(if (testing) "Testing…" else "Test my Gemini key") }
                if (testResult.isNotBlank()) Text(testResult, color = if (testOk) Good else Color(0xFFFF6B6B), fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                PlainField("Script model", s.scriptModel) { s.scriptModel = it }
                Spacer(Modifier.height(6.dp))
                PlainField("Research model (uses Google Search)", s.researchModel) { s.researchModel = it }
                Spacer(Modifier.height(6.dp))
                var auto by remember { mutableStateOf(s.autoSwitchModels) }
                ToggleRow(
                    "Auto-switch AI models",
                    "When a model's free limit runs out, the app moves to the next free model on your key: newer Gemini Flash models, then Gemma (much bigger free limit). If every one is used up, the script is written again by itself after the midnight-Pacific reset. Free tier only: no extra cost.",
                    auto,
                ) { auto = it; s.autoSwitchModels = it }
            }

            // 3.52: thin app + your own server (Open WebUI / Ollama / LiteLLM) and live web research with no key.
            Section("Live research and your own AI server") {
                var live by remember { mutableStateOf(s.liveResearch) }
                ToggleRow(
                    "Live web research (free, no key)",
                    "When Gemini can't research, the app reads today's Google News headlines, Wikipedia, Hacker News and the top pages itself, so scripts use up-to-date facts with sources. About 15 seconds.",
                    live,
                ) { live = it; s.liveResearch = it }
                PlainField("Your SearXNG server (optional), e.g. https://search.example.com", s.searchServerUrl) { s.searchServerUrl = it }
                Hint("Your own AI server writes every script first (Open WebUI, Harbor, Ollama, LiteLLM — any OpenAI-compatible address). If it is off or takes over 75 s, the free AIs write it as before. Leave empty to skip.")
                PlainField("Server address, e.g. https://ai.example.com or http://100.64.0.5:11434", s.myAiUrl) { s.myAiUrl = it }
                SecretField("Server API key (Open WebUI: Settings → Account → API key)", s.myAiKey) { s.myAiKey = it }
                PlainField("Model (optional), e.g. qwen3:8b", s.myAiModel) { s.myAiModel = it }
            }
            Section("Backup AI for scripts (free)") {
                Hint("Scripts never stop: the app tries every free AI below and switches instantly when one runs out. Each key is free (sign in, create a key, paste it). Add as many as you can; Z.ai and NVIDIA have the most free room.")
                Spacer(Modifier.height(6.dp))
                val statuses = remember { com.videostudio.app.ai.BackupAi.all(s.aiKeys()).associate { it.id to com.videostudio.app.ai.BackupAi.status(it) } }
                @Composable
                fun KeyRow(id: String, title: String, page: String, value: String, onSet: (String) -> Unit) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        val st = statuses[id] ?: ""
                        Text(st, fontSize = 12.sp, color = if (st == "ready") Good else Muted)
                    }
                    TextButton(onClick = { open(page) }) { Text("Get a free key") }
                    SecretField("$title key", value, onSet)
                }
                KeyRow("zai", "Z.ai GLM — free Chinese models, the most room", "https://z.ai/manage-apikey/apikey-list", s.zaiKey) { s.zaiKey = it }
                KeyRow("nvidia", "NVIDIA — big free models (phone check)", "https://build.nvidia.com", s.nvidiaKey) { s.nvidiaKey = it }
                KeyRow("groq", "Groq — very fast, ~40 a day per model", "https://console.groq.com/keys", s.groqKey) { s.groqKey = it }
                KeyRow("alibaba", "Alibaba Qwen — 1M free tokens per model (Singapore region)", "https://modelstudio.console.alibabacloud.com/", s.alibabaKey) { s.alibabaKey = it }
                Hint("Alibaba: choose the Singapore region and turn on \"Free quota only\" so nothing is ever charged.")
                KeyRow("mistral", "Mistral — free plan", "https://console.mistral.ai/api-keys", s.mistralKey) { s.mistralKey = it }
                KeyRow("openrouter", "OpenRouter — free models, ~50 a day", "https://openrouter.ai/keys", s.openRouterKey) { s.openRouterKey = it }
                KeyRow("siliconflow", "SiliconFlow — free small Qwen/GLM models", "https://cloud.siliconflow.com/account/ak", s.siliconFlowKey) { s.siliconFlowKey = it }
                // 3.23: from the awesome-free-llm-apis list; the strongest free writers first.
                KeyRow("cerebras", "Cerebras — very fast free tier", "https://cloud.cerebras.ai/", s.cerebrasKey) { s.cerebrasKey = it }
                KeyRow("sambanova", "SambaNova — free tier (DeepSeek, Llama)", "https://cloud.sambanova.ai/apis", s.sambanovaKey) { s.sambanovaKey = it }
                KeyRow("huggingface", "Hugging Face — monthly free credits, many open models", "https://huggingface.co/settings/tokens", s.huggingfaceKey) { s.huggingfaceKey = it }
                KeyRow("github", "GitHub Models — free with a GitHub account", "https://github.com/settings/tokens", s.githubModelsKey) { s.githubModelsKey = it }
                KeyRow("scaleway", "Scaleway — free tokens", "https://console.scaleway.com/generative-api/models", s.scalewayKey) { s.scalewayKey = it }
                KeyRow("llm7", "LLM7.io — 91 models incl. DeepSeek V4 Pro (free token)", "https://token.llm7.io", s.llm7Key) { s.llm7Key = it }
                KeyRow("modelscope", "ModelScope — DeepSeek V4.1, ~2,000 a day", "https://modelscope.cn/my/myaccesstoken", s.modelScopeKey) { s.modelScopeKey = it }
                KeyRow("opencode", "OpenCode Zen — Mistral Large 4, DeepSeek V4.1", "https://opencode.ai/auth", s.openCodeKey) { s.openCodeKey = it }
                KeyRow("gonka", "Gonka Broker — GLM-5.3, DeepSeek V4, MiniMax (~1M tokens a month)", "https://app.gonkabroker.com/signup", s.gonkaKey) { s.gonkaKey = it }
                KeyRow("ollama", "Ollama Cloud — DeepSeek V4 Pro, MiniMax M3", "https://ollama.com/settings/keys", s.ollamaKey) { s.ollamaKey = it }
                KeyRow("kilo", "Kilo Code — free models, 200 an hour", "https://app.kilo.ai/profile", s.kiloKey) { s.kiloKey = it }
                KeyRow("cohere", "Cohere — Command models, 1,000 a month", "https://dashboard.cohere.com/api-keys", s.cohereKey) { s.cohereKey = it }
                KeyRow("agnes", "Agnes AI — agnes-3.0-flash", "https://platform.agnes-ai.com/settings/apiKeys", s.agnesKey) { s.agnesKey = it }
                KeyRow("xai", "Grok (xAI) — free monthly credits", "https://console.x.ai/", s.xaiKey) { s.xaiKey = it }
                KeyRow("chutes", "Chutes.ai — DeepSeek-R1", "https://chutes.ai/", s.chutesKey) { s.chutesKey = it }
                KeyRow("glhf", "Glhf.chat — Llama 3.1 70B", "https://glhf.chat/", s.glhfKey) { s.glhfKey = it }
                KeyRow("ovh", "OVHcloud AI — Qwen3.8 (works without a key, slow)", "https://www.ovhcloud.com/en/public-cloud/ai-endpoints/catalog/", s.ovhKey) { s.ovhKey = it }
                Spacer(Modifier.height(8.dp))
                Text("Cloudflare Workers AI — ~20-40 a day", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { open("https://dash.cloudflare.com/profile/api-tokens") }) { Text("Get a free token (Workers AI)") }
                PlainField("Cloudflare account ID", s.cloudflareAccount) { s.cloudflareAccount = it }
                SecretField("Cloudflare API token", s.cloudflareToken) { s.cloudflareToken = it }
                KeyRow("pollinations", "Pollinations — optional key", "https://enter.pollinations.ai", s.pollinationsKey) { s.pollinationsKey = it }
                Spacer(Modifier.height(8.dp))
                var keyless by remember { mutableStateOf(s.keylessBackup) }
                ToggleRow(
                    "Try Pollinations without a key",
                    "A last resort that may not answer (Pollinations now prefers a key). The script topic is sent to it.",
                    keyless,
                ) { keyless = it; s.keylessBackup = it }
                Hint("Order tried: Z.ai → NVIDIA → Gemini (all free models) → Groq → Alibaba → Mistral → OpenRouter → SiliconFlow → Cloudflare → Pollinations. Used-up services rest by themselves and come back. No billing is ever turned on.")
            }

            Section("Stock photos (optional)") {
                Hint("Optional. A Pexels key (if you already have one) lets photo scenes play real stock video clips.")
                Spacer(Modifier.height(6.dp))
                SecretField("Pexels API key", s.pexelsKey) { s.pexelsKey = it }
                Spacer(Modifier.height(10.dp))
                Hint("Pixabay (free key at pixabay.com/api/docs, sign in, the key is shown on that page): millions of HD photos and vertical stock videos. Pexels has paused new keys, so Pixabay is the one to get.")
                TextButton(onClick = { open("https://pixabay.com/api/docs/") }) { Text("Open Pixabay API page") }
                SecretField("Pixabay API key", s.pixabayKey) { s.pixabayKey = it }
                Spacer(Modifier.height(6.dp))
                Hint("Without any key, pictures still come from Wikipedia, Wikimedia Commons, NASA, The Met museum and Openverse.")
            }

            Section("Channel format") {
                PlainField("Series name (badge on the first scene)", s.seriesName) { s.seriesName = it }
                Spacer(Modifier.height(6.dp))
                PlainField("Series promise", s.seriesPromise) { s.seriesPromise = it }
                Spacer(Modifier.height(6.dp))
                PlainField("Hashtags you always like (no #)", s.defaultHashtags) { s.defaultHashtags = it }
                Spacer(Modifier.height(10.dp))
                var ai by remember { mutableStateOf(s.aiLabel) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("AI label")
                        Hint("Adds the line below to descriptions and sets the AI-made flag on YouTube, TikTok and Facebook.")
                    }
                    Switch(ai, { ai = it; s.aiLabel = it })
                }
                Spacer(Modifier.height(6.dp))
                PlainField("AI label text", s.aiLabelText) { s.aiLabelText = it }
            }

            Section("Voice and video") {
                Text("Voice speed")
                var rate by remember { mutableStateOf(s.voiceRate) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (r in listOf("-5%", "+0%", "+8%", "+15%", "+25%")) {
                        FilterChip(selected = rate == r, onClick = { rate = r; s.voiceRate = r }, label = { Text(r) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Video quality")
                var q by remember { mutableStateOf(s.quality) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = q == "1080", onClick = { q = "1080"; s.quality = "1080" }, label = { Text("1080p (best)") })
                    FilterChip(selected = q == "720", onClick = { q = "720"; s.quality = "720" }, label = { Text("720p (faster)") })
                }
                Spacer(Modifier.height(8.dp))
                var smooth by remember { mutableStateOf(s.smooth60) }
                ToggleRow("Smooth motion (60 fps)", "Silkier animations and transitions. Rendering takes about twice as long.", smooth) {
                    smooth = it; s.smooth60 = it
                }
                Text("3D split screen", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Hint("Pictures and motion graphics on top, a live 3D animation for each scene below (globe, network, coins, DNA, 3D charts...).")
                var split by remember { mutableStateOf(s.split3dMode) }
                for ((id, label) in listOf("always" to "Every video (recommended)", "mix" to "Every other video", "off" to "Off")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = split == id, onClick = { split = id; s.split3dMode = id })
                        Text(label, fontSize = 14.sp)
                    }
                }
                var stageClips by remember { mutableStateOf(s.stageClips) }
                ToggleRow("Real 3D animation clips", "Zach D Films style: the bottom half plays a real 3D-rendered animation of what each scene says (free Pixabay/Pexels key needed), checked by Gemini. Scenes without a good clip use the built-in cinematic 3D.", stageClips) {
                    stageClips = it; s.stageClips = it
                }
                var autoMake by remember { mutableStateOf(s.autoMake) }
                ToggleRow("Make the video right after the script", "One tap on New video: the script, voice, pictures and the finished video, without waiting for you in between.", autoMake) {
                    autoMake = it; s.autoMake = it
                }
                var gpu by remember { mutableStateOf(s.gpuRender) }
                ToggleRow("Fast rendering on the graphics chip", "Draws the video on the phone's graphics chip (Android 10+), many times faster, same quality. If it ever fails, the app renders the normal way by itself.", gpu) {
                    gpu = it; s.gpuRender = it
                }
                var backdrops by remember { mutableStateOf(s.backdrops) }
                ToggleRow("Pictures behind talking scenes", "Each talking scene shows a matching photo or clip behind the words, toned so the text stays easy to read.", backdrops) {
                    backdrops = it; s.backdrops = it
                }
                var music by remember { mutableStateOf(s.music) }
                ToggleRow("Background music", "A soft music bed made on the phone (no copyright), lowered automatically while the voice speaks.", music) {
                    music = it; s.music = it
                }
                var sfx by remember { mutableStateOf(s.soundEffects) }
                ToggleRow("Sound effects", "A light whoosh on every scene change.", sfx) { sfx = it; s.soundEffects = it }
                var ev by remember { mutableStateOf(s.expressiveVoice) }
                ToggleRow("Natural human voice (Gemini)", "A real-sounding narrator from Gemini's voice library (on by default). If Gemini cannot answer, Microsoft's most natural voice is used. A robotic phone voice is never used.", ev) { ev = it; s.expressiveVoice = it }
                if (ev) {
                    var vn by remember { mutableStateOf(s.expressiveVoiceName) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (v in com.videostudio.app.voice.GeminiTts.VOICES) FilterChip(selected = vn == v, onClick = { vn = v; s.expressiveVoiceName = v }, label = { Text(com.videostudio.app.voice.GeminiTts.label(v), fontSize = 12.sp) })
                    }
                }
                // 3.30: multi-language (viewers in other countries pick their language).
                var ml by remember { mutableStateOf(s.multiLanguage) }
                ToggleRow("Multi-language: Hindi, Bangla, Spanish, French, Portuguese", "Every video in 5 languages most people know: YouTube shows each viewer the title and description in their language, with subtitles in it (also for videos posted through Buffer, once you sign in to YouTube here), and keeps it for their next video. The voice is made in all 5 too (natural voices) to add as YouTube audio languages. On Facebook and Instagram, turn on Meta's \"Translate your voice with Meta AI\" once in the professional dashboard (viewers then hear the voice in their language).", ml) { ml = it; s.multiLanguage = it }
                if (ml) {
                    var dv by remember { mutableStateOf(s.dubVoices) }
                    ToggleRow("Voice in the 5 languages", "After posting, the video's voice is recorded in Hindi, Bangla, Spanish, French and Portuguese with natural voices, with the same music. Add them on YouTube from the video's page (\"Voice languages\"): viewers then pick the audio language.", dv) { dv = it; s.dubVoices = it }
                    Text("The 5 above are always on; tap more for titles and descriptions only.", fontSize = 12.sp)
                    var langs by remember { mutableStateOf(s.languages) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for ((code, name) in com.videostudio.app.ai.Translate.LANGUAGES) FilterChip(selected = code in langs, onClick = {
                            langs = com.videostudio.app.ai.Translate.withFive(if (code in langs) langs - code else langs + code); s.languages = langs
                        }, label = { Text(name, fontSize = 12.sp) })
                    }
                    var tracks by remember { mutableStateOf(s.subtitleTracks) }
                    Text("Subtitle tracks (English + the first ones above): $tracks", fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (n in listOf(5, 8)) FilterChip(selected = tracks == n, onClick = { tracks = n; s.subtitleTracks = n }, label = { Text("$n", fontSize = 12.sp) })
                    }
                }
                var skFx by remember { mutableStateOf(s.skillFx) }
                ToggleRow("Pixel bursts + film looks", "Coins, confetti, fireworks, POW and flames on the words that call for them, a spotlight sweep on the hook, and a film look (newsreel, risograph, CRT, blueprint...) picked for the topic.", skFx) { skFx = it; s.skillFx = it }
                var st by remember { mutableStateOf(s.stutter12) }
                ToggleRow("12 fps handmade graphics", "Graphics move in deliberate steps (documentary style) while captions and camera stay smooth. Paper sketch always uses it.", st) { st = it; s.stutter12 = it }
                Spacer(Modifier.height(10.dp))
                Text("Video look")
                var lookMode by remember { mutableStateOf(s.lookMode) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    for ((id, label) in listOf("mix" to "Mix of all", "glass" to "Liquid glass", "paper" to "Paper sketch", "kinetic" to "Kinetic type", "classic" to "Classic dark")) {
                        FilterChip(selected = lookMode == id, onClick = { lookMode = id; s.lookMode = id }, label = { Text(label, fontSize = 12.sp) })
                    }
                }
                Hint("Liquid glass: frosted UI cards, theme switches, cursor clicks. Paper sketch: whiteboard explainer with marker and highlighter. Kinetic type: the spoken words slam in huge. Every video still differs from the last.")
            }

            YouTubeSettings(app)

            Section("Get monetized") {
                Hint("Every video is checked against YouTube's rules before you post (see \"YouTube check\" on the Video tab). What YouTube asks for:")
                Spacer(Modifier.height(6.dp))
                for (step in com.videostudio.app.compliance.YouTubeCheck.YPP_STEPS) {
                    Row(Modifier.padding(vertical = 3.dp)) {
                        Text("•", color = Accent, modifier = Modifier.width(16.dp))
                        Text(step, fontSize = 13.sp, modifier = Modifier.weight(1f))
                    }
                }
            }

            Section("About") {
                Text("Video Studio ${com.videostudio.app.BuildConfig.VERSION_NAME} (build ${com.videostudio.app.BuildConfig.VERSION_CODE})")
                Spacer(Modifier.height(6.dp))
                Hint(
                    "Keys are stored only on this phone, in the app's private storage. Videos are made on the phone: only the script requests (Gemini), " +
                        "the voice (Microsoft) and the apps you post with use the internet."
                )
                Spacer(Modifier.height(6.dp))
                Hint("Free resources used: Google Noto Animated Emoji (CC BY 4.0), fonts Anton, Bebas Neue, Archivo Black, Poppins and Inter (SIL Open Font License), Lottie (Apache 2.0), Google ML Kit subject segmentation, pictures from Wikipedia, Wikimedia Commons, NASA, The Met and Openverse.")
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun YouTubeSettings(app: App) {
    val s = app.settings
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val yt = remember { YouTube(s) }
    var signedIn by remember { mutableStateOf(yt.signedIn) }
    var signingIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Section("Advanced: YouTube direct upload (optional)") {
        Hint(
            "Not needed: Post to all already opens the YouTube app. Only for developers with their own Google Cloud project: Google Cloud Console → " +
                "APIs & Services → enable \"YouTube Data API v3\", then Google Auth Platform → Clients → Create client, type \"Desktop app\". " +
                "Paste its client ID and secret."
        )
        Spacer(Modifier.height(6.dp))
        PlainField("OAuth client ID (…apps.googleusercontent.com)", s.youtubeClientId) { s.youtubeClientId = it }
        Spacer(Modifier.height(6.dp))
        SecretField("OAuth client secret (GOCSPX-…)", s.youtubeClientSecret) { s.youtubeClientSecret = it }
        Spacer(Modifier.height(8.dp))
        Hint(
            "Common problems, already handled with clear messages: \"Access blocked\" → add your Gmail under Google Auth Platform → Audience → Test users. " +
                "Sign-in ends after 7 days → press \"Publish app\" on the same page. Videos stuck as private → Google locks uploads from " +
                "unverified projects to private until the project passes YouTube's audit."
        )
        Spacer(Modifier.height(8.dp))
        if (signedIn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill("Signed in", Good)
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = { s.signOutYouTube(); signedIn = false }) { Text("Sign out") }
            }
        } else {
            OutlinedButton(
                enabled = !signingIn,
                onClick = {
                    error = yt.configProblem()
                    if (error != null) return@OutlinedButton
                    signingIn = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { yt.signIn(ctx as Activity) } }
                        signingIn = false
                        signedIn = yt.signedIn
                        r.onSuccess { Toast.makeText(ctx, "Signed in to YouTube", Toast.LENGTH_SHORT).show() }
                            .onFailure { error = it.message ?: "Sign-in failed" }
                    }
                },
            ) { Text(if (signingIn) "Waiting for Google…" else "Sign in with Google") }
            if (signingIn) {
                Hint("Pick your account, press Continue on Google's page, then come back here. Stuck? Cancel and try again.")
                TextButton(onClick = { yt.cancelSignIn() }) { Text("Cancel sign-in", color = Danger) }
            }
        }
        error?.let {
            Spacer(Modifier.height(6.dp))
            Hint(it, Danger)
        }
    }
}

@Composable
private fun ToggleRow(title: String, hint: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Hint(hint)
        }
        Switch(value, onChange)
    }
}

/** A text field that saves on every change. */
@Composable
private fun PlainField(label: String, initial: String, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf(initial) }
    OutlinedTextField(v, { v = it; onSave(it) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true)
}

@Composable
private fun SecretField(label: String, initial: String, onSave: (String) -> Unit) {
    var v by remember(initial) { mutableStateOf(initial) }
    var show by remember { mutableStateOf(false) }
    OutlinedTextField(
        v, { v = it; onSave(it) }, Modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (show) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = { TextButton(onClick = { show = !show }) { Text(if (show) "Hide" else "Show") } },
    )
}
