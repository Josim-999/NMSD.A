package com.videostudio.app.ui

import android.app.Activity
import com.videostudio.app.work.CardHelp
import com.videostudio.app.upload.Schedule
import com.videostudio.app.compliance.YouTubeCheck
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videostudio.app.App
import com.videostudio.app.MainActivity
import com.videostudio.app.data.Project
import com.videostudio.app.data.Scene
import com.videostudio.app.upload.Share
import com.videostudio.app.upload.YouTube
import com.videostudio.app.work.JobState
import com.videostudio.app.work.Pipeline
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TYPES = listOf("hook", "statement", "stat", "list", "steps", "compare", "emoji", "question", "photo", "outro")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectScreen(app: App, id: String, onBack: () -> Unit, onSettings: () -> Unit) {
    val projects by app.store.projects.collectAsState()
    val jobs by app.jobs.state.collectAsState()
    val p = projects.firstOrNull { it.id == id }
    val job = jobs[id]
    var tab by rememberSaveable { mutableIntStateOf(if (p != null && p.video(app.store.root).exists()) 1 else 0) }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Bg,
        topBar = {
            TopAppBar(
                title = { Text(p?.displayTitle() ?: "", maxLines = 1, fontWeight = FontWeight.Bold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { if (p != null) IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Bg),
            )
        },
    ) { pad ->
        if (p == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { Hint("This video was deleted.") }
            return@Scaffold
        }
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab, containerColor = Bg, contentColor = Accent) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Script") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Video & upload") })
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (job != null) JobCard(app, job)
                if (job?.running != true && p.error.isNotBlank()) {
                    val ctx = LocalContext.current
                    val help = rememberHelp(app, p, job)
                    Section(if (help?.waiting == true) CardHelp.WAITING else "Something went wrong") {
                        if (help != null) {
                            Text(help.reason)
                            if (help.fix != CardHelp.Fix.OPEN) HelpButton(app, p, help) {}
                            Spacer(Modifier.height(8.dp))
                        }
                        SelectionContainer { Text(p.error, color = Danger) }
                        // 3.53: the phone keeps stopping the app in the background -> one tap to allow background work.
                        if (p.error.contains("stopped Video Studio", true) && !com.videostudio.app.work.BatteryHelp.exempt(ctx)) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = {
                                runCatching {
                                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                        android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                }
                            }) { Text("Allow background work") }
                        }
                        if (p.error.contains("Settings", true)) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onSettings) { Text("Open Settings") }
                        }
                    }
                }
                if (tab == 0) ScriptTab(app, p, job) { tab = 1 } else VideoTab(app, p, job)
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    if (confirmDelete && p != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this video?") },
            text = { Text("The script, voice and video file are removed from the app. Videos already posted stay online.") },
            confirmButton = {
                TextButton(onClick = {
                    app.jobs.cancel(id)
                    app.store.delete(id)
                    confirmDelete = false
                    onBack()
                }) { Text("Delete", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun JobCard(app: App, job: JobState) {
    Section(if (job.running) job.step else if (job.error != null) "Failed" else job.step) {
        if (job.running) {
            val prog = job.progress
            if (prog != null) LinearProgressIndicator(progress = { prog }, modifier = Modifier.fillMaxWidth(), color = Accent)
            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = Accent)
            Spacer(Modifier.height(8.dp))
        }
        for (line in job.log.takeLast(8)) {
            Text(
                line, fontSize = 13.sp,
                color = when {
                    line.startsWith("Error") || line.startsWith("✕") -> Danger
                    line.startsWith("✓") -> Good
                    else -> Muted
                },
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            if (job.running) TextButton(onClick = { app.jobs.cancel(job.projectId) }) { Text("Stop") }
            else TextButton(onClick = { app.jobs.clear(job.projectId) }) { Text("Hide") }
        }
    }
}

@Composable
private fun ScriptTab(app: App, p: Project, job: JobState?, toVideo: () -> Unit) {
    val busy = job?.running == true
    // Local, editable copy of the scenes; saved with "Save changes".
    val scenes = remember(p.id, p.updated) { mutableStateListOf<Scene>().apply { addAll(p.scenes.map { it.copy() }) } }
    var dirty by remember(p.id, p.updated) { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf("") }

    if (p.scenes.isEmpty()) {
        Section("No script yet") {
            Hint(if (busy) "The script is being written…" else "Tap below to research and write the script.")
            if (!busy) {
                Spacer(Modifier.height(10.dp))
                Button(onClick = { app.jobs.run(p.id, "script") }) { Text("Write the script") }
            }
        }
        return
    }

    val words = p.scenes.sumOf { it.say.split(Regex("\\s+")).size }
    Hint("${p.scenes.size} scenes · $words words · about ${(words / 2.9).toInt()} s")
    if (p.writer == com.videostudio.app.work.Pipeline.BUILT_IN) {
        Section("Written by the built-in writer") {
            Hint("Every AI was busy, so this is only a draft from Wikipedia facts; it is never made into a video as it is. Tap \"Make the video\": the AI writes the script first, then the video is made (if every AI is still busy it waits and goes on by itself). To never see this: add free Gemini keys and a few free AI keys in Settings (they are used before your paid key).")
        }
    } else if (p.writer.isNotBlank()) Hint("Written by ${p.writer}" + if (p.scriptScore >= 0) " · playbook score ${p.scriptScore}/100" else "", Muted)
    if (p.hookOptions.isNotEmpty() && !busy) {
        Section("Other hooks") {
            Hint("The writer tried several proven hook formulas and put the strongest first. Tap one to use it instead.")
            for (h in p.hookOptions) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Text(h, Modifier.weight(1f), fontSize = 14.sp)
                    TextButton(onClick = {
                        val f = app.store.get(p.id) ?: p
                        val old = f.scenes.first().say
                        f.scenes[0] = f.scenes[0].copy(say = h, text = h.trimEnd('.', '!').split(" ").take(7).joinToString(" "))
                        f.hookOptions = (f.hookOptions - h) + old
                        app.store.save(f)
                    }) { Text("Use") }
                }
            }
        }
    }

    Button(
        onClick = {
            if (dirty) save(app, p, scenes)
            app.jobs.run(p.id, "render")
            toVideo()
        },
        enabled = !busy,
        modifier = Modifier.fillMaxWidth().height(54.dp),
        shape = RoundedCornerShape(16.dp),
    ) { Text(if (p.video(app.store.root).exists()) "Make the video again" else "Make the video", fontWeight = FontWeight.Bold) }
    // 3.32: tell the owner the video finishes by itself.
    Hint(if (com.videostudio.app.cloud.CloudMake.ready(app.settings)) "Finishes by itself, even if you close the app. A copy is also made on your free cloud phone and comes back by itself if this phone stops the app."
        else "Finishes by itself, even if you close the app (it starts again where Android stopped it). For a cloud copy too: Settings → Cloud.", Muted)
    if (p.video(app.store.root).exists()) {
        TextButton(onClick = toVideo) { Text("Watch the current video →") }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Hint(
            if (p.style >= 0) "Look: ${com.videostudio.app.render.Look.of(p.style).description}"
            else "Look: chosen when you make the video (different from your last video)",
            Muted,
        )
    }
    TextButton(enabled = !busy, onClick = {
        val fresh = app.store.get(p.id) ?: p
        val hist = listOfNotNull(fresh.style.takeIf { it >= 0 }) + app.settings.styleHistory
        fresh.style = com.videostudio.app.render.Look.pickFresh((System.nanoTime() % 100000).toInt(), hist, app.settings.lookMode)
        app.settings.lastStyle = fresh.style
        app.settings.styleHistory = listOf(fresh.style) + app.settings.styleHistory
        app.store.save(fresh)
    }) { Text("Shuffle look (then make the video again)") }

    scenes.forEachIndexed { i, s ->
        Section("Scene ${i + 1}") {
            OutlinedTextField(
                s.say, { v -> scenes[i] = s.copy(say = v); dirty = true },
                Modifier.fillMaxWidth(), label = { Text("Spoken line") }, enabled = !busy,
            )
            Spacer(Modifier.height(6.dp))
            SceneFields(s, !busy) { changed -> scenes[i] = changed; dirty = true }
        }
    }
    if (dirty) {
        Button(onClick = { save(app, p, scenes); dirty = false }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("Save changes") }
    }

    Section("Ask the AI to change it") {
        OutlinedTextField(
            feedback, { feedback = it }, Modifier.fillMaxWidth(),
            label = { Text("What should change?") },
            placeholder = { Text("e.g. make the hook scarier, shorter, more examples") },
            enabled = !busy,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = {
                if (dirty) save(app, p, scenes)
                val f = feedback
                app.jobs.run(p.id, "script", com.videostudio.app.work.Jobs.FEEDBACK + f)
                feedback = ""
            },
            enabled = !busy && feedback.isNotBlank(),
        ) { Text("Rewrite") }
    }

    if (p.sources.isNotEmpty()) {
        Section("Sources") {
            SelectionContainer {
                Text(p.sources.joinToString("\n") { "• ${it.claim}\n  ${it.url}" }, fontSize = 13.sp, color = Muted)
            }
        }
    }
}

private fun save(app: App, p: Project, scenes: List<Scene>) {
    val fresh = app.store.get(p.id) ?: p
    fresh.scenes = scenes.map { it.copy() }.toMutableList()
    app.store.save(fresh)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SceneFields(s: Scene, enabled: Boolean, onChange: (Scene) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (t in TYPES) {
            FilterChip(selected = s.type == t, onClick = { onChange(s.copy(type = t)) }, label = { Text(t, fontSize = 12.sp) }, enabled = enabled)
        }
    }
    @Composable
    fun field(label: String, value: String, set: (String) -> Scene) =
        OutlinedTextField(value, { onChange(set(it)) }, Modifier.fillMaxWidth(), label = { Text(label) }, enabled = enabled, singleLine = true)

    when (s.type) {
        "hook" -> { field("Text on screen", s.text) { s.copy(text = it) }; field("Emoji", s.emoji) { s.copy(emoji = it) } }
        "stat" -> { field("Number on screen", s.value) { s.copy(value = it) }; field("Title", s.label) { s.copy(label = it) } }
        "list", "steps" -> {
            field("Title", s.text) { s.copy(text = it) }
            field("Items (separate with |)", s.items.joinToString(" | ")) { v -> s.copy(items = v.split("|").map { it.trim() }.filter { it.isNotEmpty() }) }
        }
        "compare" -> {
            field("Left label", s.left) { s.copy(left = it) }
            field("Left text", s.leftText) { s.copy(leftText = it) }
            field("Right label", s.right) { s.copy(right = it) }
            field("Right text", s.rightText) { s.copy(rightText = it) }
        }
        "emoji", "outro" -> { field("Text on screen", s.text) { s.copy(text = it) }; field("Emoji", s.emoji) { s.copy(emoji = it) } }
        "question" -> field("Question on screen", s.text) { s.copy(text = it) }
        "photo" -> { field("Photo search", s.query) { s.copy(query = it) }; field("Text on screen", s.text) { s.copy(text = it) } }
        else -> { field("Text on screen", s.text) { s.copy(text = it) }; field("Highlight word", s.highlight) { s.copy(highlight = it) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.VideoTab(app: App, p: Project, job: JobState?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = app.settings
    val busy = job?.running == true
    val video = p.video(app.store.root)
    val thumb = rememberImage(p.thumb(app.store.root), 720)

    if (!video.exists()) {
        Section("No video yet") {
            Hint(if (busy) "Working on it…" else "Open the Script tab and tap Make the video.")
        }
        return
    }

    Box(
        Modifier
            .fillMaxWidth(0.62f)
            .align(Alignment.CenterHorizontally)
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(18.dp))
            .background(Surface2)
            .clickable {
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(Share.uri(ctx, video), "video/mp4")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                runCatching { ctx.startActivity(i) }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (thumb != null) Image(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Icon(Icons.Filled.PlayArrow, "Play", tint = Color.White, modifier = Modifier.width(64.dp).height(64.dp))
    }
    Hint(String.format("Tap the video to play. %.0f seconds.", p.durationSec), Muted)

    // ---- Text that goes with the post ----
    var title by remember(p.id) { mutableStateOf(p.ytTitle.ifBlank { p.displayTitle() }) }
    var description by remember(p.id) { mutableStateOf(p.description) }
    var tags by remember(p.id) { mutableStateOf(p.hashtags.joinToString(" ")) }
    var aiLabel by remember { mutableStateOf(s.aiLabel) }

    fun saveText() {
        val fresh = app.store.get(p.id) ?: p
        fresh.ytTitle = title.trim()
        fresh.description = description.trim()
        fresh.hashtags = tags.split(Regex("[\\s,]+")).map { it.removePrefix("#") }.filter { it.isNotBlank() }
        app.store.save(fresh)
        s.aiLabel = aiLabel
    }

    Section("Title, description, hashtags") {
        OutlinedTextField(title, { title = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("Title (${title.length}/100)") })
        if (p.titleOptions.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (t in p.titleOptions) FilterChip(selected = t == title, onClick = { title = t }, label = { Text(t, fontSize = 12.sp, maxLines = 1) })
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(), label = { Text("Description") }, minLines = 3)
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(tags, { tags = it }, Modifier.fillMaxWidth(), label = { Text("Hashtags (no #)") })
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("AI label")
                Hint("Adds the AI line from Settings to the caption.")
            }
            Switch(aiLabel, { aiLabel = it })
        }
    }

    // ---- YouTube rules, checked before posting (monetization) ----
    YouTubeCheckPanel(app, p, aiLabel) { saveText() }

    // ---- One button: every app on this phone, one after another ----
    PostToAll(app, p) {
        saveText()
        app.store.get(p.id) ?: p
    }

    Section("More") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = {
                saveText()
                Share.shareAny(ctx, video, Pipeline.publishText(app.store.get(p.id) ?: p, s, credits = Pipeline.credits(p.dir(app.store.root))))
            }) { Text("Share to another app…") }
            TextButton(onClick = {
                saveText()
                Share.copy(ctx, "caption", Pipeline.publishText(app.store.get(p.id) ?: p, s, credits = Pipeline.credits(p.dir(app.store.root))))
                toast(ctx, "Caption copied")
            }) { Text("Copy caption") }
        }
        TextButton(onClick = {
            scope.launch {
                val where = withContext(Dispatchers.IO) { runCatching { Share.saveToGallery(ctx, video, p.displayTitle()) } }
                toast(ctx, where.fold({ "Saved to $it" }, { "Could not save: ${it.message}" }))
            }
        }) { Text("Save to gallery") }
    }

    // ---- Schedule for US viewers: YouTube publishes it at the time, the phone can be offline ----
    ScheduleSection(app, p, busy) { saveText() }

    // ---- Direct YouTube upload: only for people who set up their own Google Cloud client ----
    YouTubeDirect(app, busy) { visibility ->
        saveText()
        app.jobs.run(p.id, "upload", visibility)
    }

    if (p.uploads.isNotEmpty()) {
        Section("Posted") {
            for (u in p.uploads.asReversed()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                    Text("${Share.name(u.platform)} · ${u.visibility}", Modifier.weight(1f), fontSize = 14.sp)
                    if (u.url.startsWith("http")) {
                        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.url))) } }) { Text("Open") }
                    }
                }
            }
        }
    }
}

/**
 * "Post to all": opens TikTok, Instagram, YouTube, Facebook... one after another with the video
 * attached and the caption copied. Coming back to this screen moves on to the next app.
 */
@Composable
private fun PostToAll(app: App, p: Project, freshProject: () -> Project) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = app.settings
    val state by app.postAll.state.collectAsState()
    val active = state?.takeIf { it.projectId == p.id }
    var preparing by remember { mutableStateOf(false) }

    if (active != null) {
        PostAllProgress(app, active)
        return
    }

    val installed = remember { Share.targets.filter { Share.isInstalled(ctx, it.key) }.map { it.key }.toSet() }
    val chosen = remember {
        val saved = s.postTargets.filter { it in installed }
        mutableStateListOf<String>().apply { addAll(saved.ifEmpty { Share.mainFor(installed, s) }) }
    }
    val posted = p.uploads.map { it.platform }.toSet()

    // 3.29 (owner): automatic upload like YouTube, first on the screen. TikTok, Instagram and the Facebook Page go through
    // Upload-Post (the approved app; one key, one-click sign-in); YouTube uses the direct upload when it is signed in.
    Section("Upload automatically (no app opens)") {
        // 3.31 (owner): one tap through the owner's own Buffer account (Instagram, Facebook Page, TikTok connected there).
        // 3.50 (owner: "Buffer same issue 401"): Buffer stays on screen whenever its key is set, even while Buffer has no
        // channel connected; before, the Buffer box vanished then and only Upload-Post (with a 401) was left.
        val bufferReady = s.bufferKey.isNotBlank()
        if (bufferReady) {
            val noChannel = s.bufferChannels.none { it.id in s.bufferChosen }
            BufferUpload(app, p, freshProject)
            var more by remember { mutableStateOf(noChannel) }
            TextButton(onClick = { more = !more }) { Text(if (more) "Hide Buffer setup" else "Buffer key and channels") }
            if (more) BufferSetup(app)
            var other by remember { mutableStateOf(false) }
            TextButton(onClick = { other = !other }) { Text(if (other) "Hide Upload-Post" else "Upload-Post (used only when the Buffer key is empty)") }
            if (other) AutoPostSetup(app)
        } else if (s.autoPostKey.isBlank()) {
            Hint("Recommended: your Buffer account (Instagram, Facebook Page and TikTok are already connected there).")
            BufferSetup(app)
            var other by remember { mutableStateOf(false) }
            TextButton(onClick = { other = !other }) { Text(if (other) "Hide Upload-Post" else "Or use Upload-Post instead") }
            if (other) AutoPostSetup(app)
        } else if (false) {
            AutoPostSetup(app)
        } else {
            val yt = remember { YouTube(s) }
            val ytDirect = yt.configProblem() == null && yt.signedIn
            val plats = s.autoPostPlatforms
            Hint("Uploads this video by itself to ${plats.joinToString { com.videostudio.app.upload.AutoPost.name(it) }}" +
                (if ("facebook" in plats && s.autoPostPageName.isNotBlank()) " (Page: ${s.autoPostPageName})" else "") +
                ". No app opens; it keeps going if you leave Video Studio." + if ("youtube" in plats && ytDirect) " YouTube uses your direct YouTube upload." else "")
            val last = remember { mutableStateOf(s.lastAutoPost(p.id)) }
            if (last.value.isNotBlank()) Hint(last.value)
            Button(enabled = plats.isNotEmpty() && !app.jobs.isRunning(p.id), modifier = Modifier.fillMaxWidth(), onClick = {
                val fresh = freshProject()
                // 3.32: resumable (a resume uses Pipeline.autoPostAll, which skips networks already posted to).
                app.jobs.run(fresh.id, "autopost") { pipeline ->
                    val results = ArrayList<String>()
                    var rest = plats
                    if ("youtube" in plats && ytDirect) {
                        results += runCatching { pipeline.uploadYouTube(app.store.get(fresh.id) ?: fresh, "public"); "YouTube: posted" }.getOrElse { "YouTube: ${it.message?.take(80)}" }
                        rest = plats - "youtube"
                    }
                    if (rest.isNotEmpty()) {
                        val video = fresh.video(app.store.root)
                        val credits = Pipeline.credits(fresh.dir(app.store.root))
                        val caps = com.videostudio.app.upload.Captions.all(listOf("tiktok", "instagram", "facebook", "youtube"), fresh, s, credits)
                        results += runCatching {
                            com.videostudio.app.upload.AutoPost(s.autoPostKey).upload(video, s.autoPostProfile, rest, fresh.ytTitle.ifBlank { fresh.displayTitle() }, caps, s.autoPostPageId)
                                .also { app.store.get(fresh.id)?.let { q -> q.uploads.add(com.videostudio.app.data.Upload("uploadpost", rest.joinToString(","), "public", System.currentTimeMillis())); app.store.save(q) } }
                        }.getOrElse { "Upload-Post: ${it.message?.take(160)}" }
                    }
                    s.setLastAutoPost(fresh.id, results.joinToString(" · "))
                }
                toast(ctx, "Uploading to ${plats.joinToString { com.videostudio.app.upload.AutoPost.name(it) }}…")
            }) { Text("Upload to all ${plats.size} automatically", fontWeight = FontWeight.Bold) }
            var more by remember { mutableStateOf(false) }
            TextButton(onClick = { more = !more }) { Text(if (more) "Hide account setup" else "Accounts, Page and networks") }
            if (more) AutoPostSetup(app)
        }
    }

    // 3.36: the 5 languages on this video (Hindi, Bangla, Spanish, French, Portuguese).
    if (s.multiLanguage) Section("🌍 Voice languages") { VoiceLanguages(app, freshProject()) }

    Section("Or post in each app yourself") {
        Hint("Uses the apps on this phone, where you are already signed in. Each app opens with the video, and its own caption and hashtags (made for that app) are copied: long-press the caption box → Paste, tap Post, come back, and the next app opens.")
        // 3.30: multi-language on Meta. Meta does the voice translation itself; apps cannot switch it on for you.
        if (s.multiLanguage) Hint("🌍 Viewers in other countries: in Facebook and Instagram, switch on \"Translate your voice with Meta AI\" on the share screen (or once in your professional dashboard). Viewers then pick their language and hear your video in it. YouTube gets translated titles and subtitles automatically.")
        var showCaps by remember { mutableStateOf(false) }
        TextButton(onClick = { showCaps = !showCaps }) { Text(if (showCaps) "Hide captions for each app" else "See the caption for each app") }
        if (showCaps) {
            val fresh0 = freshProject()
            val caps = com.videostudio.app.upload.Captions.all(
                Share.targets.map { it.key }.filter { it in installed }, fresh0, s, Pipeline.credits(fresh0.dir(app.store.root)),
            )
            for ((k, text) in caps) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(Share.name(k), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { Share.copy(ctx, "caption", text); toast(ctx, "${Share.name(k)} caption copied") }) { Text("Copy") }
                }
                Hint(text)
                Spacer(Modifier.height(6.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        for (t in Share.targets) {
            val has = t.key in installed
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = has) { if (t.key in chosen) chosen.remove(t.key) else chosen.add(t.key) },
            ) {
                Checkbox(t.key in chosen, { if (it) chosen.add(t.key) else chosen.remove(t.key) }, enabled = has)
                Text(t.name, Modifier.weight(1f), color = if (has) Color.White else Muted)
                when {
                    !has -> Hint("not installed")
                    t.key in posted -> Pill("posted", Good)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        // Keep the order of the list, whatever order the boxes were ticked in.
        val ordered = Share.targets.map { it.key }.filter { it in chosen }
        Button(
            onClick = {
                s.postTargets = ordered
                val fresh = freshProject()
                preparing = true
                scope.launch {
                    val uri = withContext(Dispatchers.IO) {
                        runCatching { Share.galleryUri(ctx, fresh.video(app.store.root), fresh.displayTitle()) }
                    }
                    preparing = false
                    uri.onSuccess {
                        val credits = Pipeline.credits(fresh.dir(app.store.root))
                        app.postAll.start(
                            fresh.id, ordered, it,
                            caption = Pipeline.publishText(fresh, s, forYouTube = false, credits = credits),
                            title = fresh.ytTitle.ifBlank { fresh.displayTitle() },
                            captions = com.videostudio.app.upload.Captions.all(ordered, fresh, s, credits),
                        )
                        app.postAll.openCurrent(ctx)
                    }.onFailure { toast(ctx, "Could not prepare the video: ${it.message}") }
                }
            },
            enabled = ordered.isNotEmpty() && !preparing,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Accent),
        ) {
            Text(
                when {
                    preparing -> "Preparing the video…"
                    ordered.isEmpty() -> if (installed.isEmpty()) "Install TikTok, Instagram, YouTube or Facebook" else "Pick at least one app"
                    else -> "Post to all ${ordered.size}"
                },
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

/** The rules that decide monetization, checked for this video, with the two declarations YouTube asks for. */
@Composable
private fun YouTubeCheckPanel(app: App, p: Project, aiLabel: Boolean, saveText: () -> Unit) {
    var kids by remember(p.id) { mutableStateOf(p.madeForKids) }
    var paid by remember(p.id) { mutableStateOf(p.paidPromotion) }
    val all by app.store.projects.collectAsState()
    val credits = remember(p.id, p.updated) { Pipeline.credits(p.dir(app.store.root)) }
    val probe = p.copy(madeForKids = kids, paidPromotion = paid)
    val items = remember(all, kids, paid, aiLabel, p.updated) { YouTubeCheck.check(probe, all, credits, aiLabel) }
    val warnings = items.count { it.level == YouTubeCheck.Level.WARN }

    fun store(change: (Project) -> Unit) {
        saveText()
        val fresh = app.store.get(p.id) ?: p
        change(fresh)
        app.store.save(fresh)
    }

    Section("YouTube check") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (warnings == 0) "Ready: follows the rules for monetization" else "$warnings to look at before posting",
                Modifier.weight(1f), fontWeight = FontWeight.Bold,
                color = if (warnings == 0) Good else Accent,
            )
        }
        Spacer(Modifier.height(8.dp))
        for (it in items) {
            Row(Modifier.padding(vertical = 4.dp)) {
                Text(
                    when (it.level) { YouTubeCheck.Level.OK -> "✓"; YouTubeCheck.Level.WARN -> "!"; YouTubeCheck.Level.INFO -> "i" },
                    color = when (it.level) { YouTubeCheck.Level.OK -> Good; YouTubeCheck.Level.WARN -> Accent; YouTubeCheck.Level.INFO -> Muted },
                    fontWeight = FontWeight.Bold, modifier = Modifier.width(22.dp),
                )
                Column(Modifier.weight(1f)) {
                    Text(it.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Hint(it.detail)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Made for kids")
                Hint("Only if children are the main audience (YouTube and US law require an honest answer).")
            }
            Switch(kids, { v -> kids = v; store { it.madeForKids = v } })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Paid promotion")
                Hint("A brand paid or gave you something for this video.")
            }
            Switch(paid, { v -> paid = v; store { it.paidPromotion = v } })
        }
    }
}

@Composable
private fun PostAllProgress(app: App, st: com.videostudio.app.upload.PostAllState) {
    val ctx = LocalContext.current
    val current = st.current
    var countdown by remember(st.index, st.waiting) { mutableIntStateOf(3) }

    // Back from one app: the next one opens by itself after a short countdown.
    LaunchedEffect(st.index, st.waiting) {
        if (current == null || st.waiting) return@LaunchedEffect
        while (countdown > 0) {
            kotlinx.coroutines.delay(1000)
            countdown--
        }
        app.postAll.openCurrent(ctx)
    }

    Section(if (st.finished) "All done" else "Posting to all your apps") {
        for ((i, key) in st.targets.withIndex()) {
            val (mark, color) = when {
                key in st.done -> "✓" to Good
                key in st.failed -> "✕" to Danger
                key in st.skipped -> "–" to Muted
                i == st.index -> "▶" to Accent
                else -> "•" to Muted
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 3.dp)) {
                Text(mark, color = color, fontWeight = FontWeight.Black, modifier = Modifier.width(26.dp))
                Text(Share.name(key), Modifier.weight(1f), color = if (i == st.index && !st.finished) Color.White else Muted)
                when {
                    key in st.done -> Hint("opened ✓", Good)
                    key in st.failed -> Hint("could not open", Danger)
                    key in st.skipped -> Hint("skipped")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        when {
            st.finished -> {
                Hint("Video Studio opened ${st.done.size} app${if (st.done.size == 1) "" else "s"} with your video. The video is also in your gallery (Movies/Video Studio).")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { app.postAll.stop() }) { Text("Close") }
                    if (st.done.isNotEmpty()) {
                        TextButton(onClick = { app.postAll.retryLast(ctx) }) { Text("Open ${Share.name(st.done.last())} again") }
                    }
                }
            }
            st.waiting && current != null -> {
                Text("Finish in ${Share.name(current)}, then come back here.", fontWeight = FontWeight.Bold)
                Hint(Share.hintFor(current, app.settings))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { app.postAll.openCurrent(ctx) }) { Text("Open ${Share.name(current)} again") }
                    TextButton(onClick = { app.postAll.skip() }) { Text("Skip") }
                }
            }
            current != null -> {
                Text("Opening ${Share.name(current)} in $countdown…", fontWeight = FontWeight.Bold)
                Hint(Share.hintFor(current, app.settings))
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { app.postAll.openCurrent(ctx) }) { Text("Open now") }
                    TextButton(onClick = { app.postAll.skip() }) { Text("Skip") }
                    TextButton(onClick = { app.postAll.stop() }) { Text("Stop", color = Danger) }
                }
                if (st.done.isNotEmpty()) {
                    TextButton(onClick = { app.postAll.retryLast(ctx) }) { Text("Didn't post in ${Share.name(st.done.last())}? Open it again") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleSection(app: App, p: Project, busy: Boolean, saveText: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = app.settings
    val yt = remember { YouTube(s) }
    val direct = yt.configProblem() == null && yt.signedIn
    var zone by remember { mutableStateOf(s.scheduleZone) }
    var minutes by remember { mutableIntStateOf(s.scheduleMinutes) }
    var day by remember(zone, minutes) { mutableIntStateOf(Schedule.firstDay(zone, minutes)) }
    val at = Schedule.at(zone, day, minutes)
    val fresh = app.store.projects.collectAsState().value.firstOrNull { it.id == p.id } ?: p

    Section("Schedule for US viewers") {
        if (fresh.scheduleState == "uploaded" && fresh.scheduledAt > System.currentTimeMillis()) {
            Text("✓ On YouTube, goes public ${Pipeline.scheduleText(fresh.scheduledAt, fresh.scheduleZone)}", color = Good, fontWeight = FontWeight.Bold)
            Hint("YouTube publishes it on its own servers: your phone can be off or offline. (${Schedule.onPhone(fresh.scheduledAt)} on your phone.)")
            Spacer(Modifier.height(10.dp))
        } else if (fresh.scheduleState == "queued") {
            Text("Waiting for internet", color = Accent, fontWeight = FontWeight.Bold)
            Hint("It uploads by itself as soon as the phone is online, then YouTube publishes it at ${Pipeline.scheduleText(fresh.scheduledAt, fresh.scheduleZone)}.")
            Spacer(Modifier.height(10.dp))
        }
        Hint("Audience time zone")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (z in Schedule.ZONES) FilterChip(selected = zone == z.id, onClick = { zone = z.id; s.scheduleZone = z.id }, label = { Text(z.label, fontSize = 12.sp) })
        }
        Hint("Day")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (d in Schedule.firstDay(zone, minutes)..6) FilterChip(selected = day == d, onClick = { day = d }, label = { Text(Schedule.dayLabel(zone, d), fontSize = 12.sp) })
        }
        Hint("Time (${Pipeline.zoneShort(zone)}) — the best times for US Shorts")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (m in Schedule.BEST_TIMES) FilterChip(selected = minutes == m, onClick = { minutes = m; s.scheduleMinutes = m }, label = { Text(Schedule.timeLabel(m), fontSize = 12.sp) })
            FilterChip(selected = minutes !in Schedule.BEST_TIMES, onClick = {
                android.app.TimePickerDialog(ctx, { _, h, min -> minutes = h * 60 + min; s.scheduleMinutes = minutes }, minutes / 60, minutes % 60, false).show()
            }, label = { Text(if (minutes in Schedule.BEST_TIMES) "Other time…" else Schedule.timeLabel(minutes), fontSize = 12.sp) })
        }
        Spacer(Modifier.height(8.dp))
        Text("Goes public: ${Pipeline.scheduleText(at, zone)}", fontWeight = FontWeight.Bold)
        Hint("That is ${Schedule.onPhone(at)} on your phone.")
        Spacer(Modifier.height(10.dp))

        fun mark(state: String) {
            saveText()
            val f = app.store.get(p.id) ?: p
            f.scheduledAt = at; f.scheduleZone = zone; f.scheduleState = state
            app.store.save(f)
        }

        if (direct) {
            Button(
                onClick = {
                    val online = ctx.getSystemService(android.net.ConnectivityManager::class.java).activeNetwork != null
                    if (online) {
                        mark("")
                        app.jobs.run(p.id, "upload", com.videostudio.app.work.Jobs.SCHEDULED)
                    } else {
                        mark("queued")
                        com.videostudio.app.work.BackgroundJob.scheduleUpload(ctx, p.id)
                        toast(ctx, "No internet now: it uploads by itself as soon as you are online.")
                    }
                },
                enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
            ) { Text("Schedule on YouTube", fontWeight = FontWeight.Bold) }
            Hint("Uploads now as private with this publish time; YouTube makes it public at the time on its own. If your Google Cloud project has not passed YouTube's free API audit, YouTube keeps API uploads private: then use the YouTube app button below, or request the audit.")
            TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://support.google.com/youtube/contact/yt_api_form"))) } }) {
                Text("Request YouTube's API audit (free)")
            }
        }
        val ytInstalled = remember { Share.isInstalled(ctx, "youtube") }
        OutlinedButton(
            onClick = {
                mark("")
                val f = app.store.get(p.id) ?: p
                Share.copy(ctx, "title", f.ytTitle.ifBlank { f.displayTitle() })
                scope.launch {
                    val uri = withContext(Dispatchers.IO) { runCatching { Share.galleryUri(ctx, f.video(app.store.root), f.displayTitle()) } }
                    uri.onSuccess { u ->
                        Share.target("youtube")?.let { t ->
                            Share.open(ctx, t, u, Pipeline.publishText(f, s, credits = Pipeline.credits(f.dir(app.store.root))), f.ytTitle.ifBlank { f.displayTitle() })
                        }
                        toast(ctx, "In YouTube: paste the title, then Visibility → Schedule → ${Schedule.onPhone(at)}")
                    }.onFailure { toast(ctx, "Could not prepare the video: ${it.message}") }
                }
            },
            enabled = ytInstalled, modifier = Modifier.fillMaxWidth(),
        ) { Text(if (ytInstalled) "Schedule in the YouTube app" else "Install YouTube to schedule there") }
        Hint("Opens YouTube with the video and the title copied. There: paste the title, tap Visibility → Schedule, and set ${Schedule.onPhone(at)} (YouTube shows your phone's time). YouTube publishes it at that time even if your phone is offline.")
    }
}

@Composable
private fun YouTubeDirect(app: App, busy: Boolean, onUpload: (String) -> Unit) {
    val yt = remember { YouTube(app.settings) }
    // Hidden unless the user set up their own Google Cloud client and signed in (Settings → Advanced).
    if (yt.configProblem() != null || !yt.signedIn) return
    var visibility by rememberSaveable { mutableStateOf(app.settings.defaultVisibility) }
    Section("YouTube direct upload (advanced)") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (v in listOf("private", "unlisted", "public")) {
                FilterChip(selected = visibility == v, onClick = { visibility = v }, label = { Text(v.replaceFirstChar { it.uppercase() }) })
            }
        }
        Button(
            onClick = { app.settings.defaultVisibility = visibility; onUpload(visibility) },
            enabled = !busy, modifier = Modifier.fillMaxWidth(),
        ) { Text("Upload to YouTube") }
    }
}

internal fun toast(ctx: android.content.Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()

/**
 * 3.29: the one-time automatic-upload setup, right on the video screen: free Upload-Post account, its key, one-click
 * sign-in to each network on its connect page, then the Facebook Page and the networks to post to.
 */
/** 3.31: one-tap upload through Buffer: YouTube direct (when signed in), then the video once to Buffer and a post per channel. */
@Composable
private fun BufferUpload(app: App, p: Project, freshProject: () -> Project) {
    val ctx = LocalContext.current
    val s = app.settings
    val chosen = s.bufferChannels.filter { it.id in s.bufferChosen }
    val yt = remember { YouTube(s) }
    val ytDirect = yt.configProblem() == null && yt.signedIn
    val ytViaBuffer = chosen.any { it.service == "youtube" }
    // 3.50: no channel connected in Buffer yet: say exactly what to do (the video waits and goes out by itself after that).
    if (chosen.isEmpty()) Text("⚠️ No channel is connected in your Buffer yet. Open buffer.com, connect TikTok, Instagram and Facebook, " +
        "then tap Buffer key and channels → 3. Check. Videos you upload now wait and go out by themselves once a channel is connected.",
        fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
    else Hint("Uploads this video by itself to " + (listOfNotNull("YouTube".takeIf { ytDirect && !ytViaBuffer }) + chosen.map { com.videostudio.app.upload.BufferPost.label(it) }).joinToString() +
        ". Posted through your Buffer account, spaced out per network so TikTok and Facebook never block the channel " +
        "(a post that must wait goes out by itself later); no app opens, and it keeps going if you leave Video Studio.")
    // 3.48: a channel Buffer says must be reconnected (only the owner can do it, in Buffer).
    if (s.bufferNotice.isNotBlank() && !(chosen.isEmpty() && s.bufferNotice.startsWith("Buffer: no channel"))) Text("⚠️ " + s.bufferNotice.take(220), fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
    // 3.45 (owner): after a Buffer upload, show every platform: uploaded or not (with the reason).
    val running = app.jobs.isRunning(p.id)
    val last = remember(running) { s.lastAutoPost(p.id) }
    val uploads = remember(running) { (app.store.get(p.id) ?: p).uploads.toList() }
    val rows = bufferStatusRows(chosen, last, uploads, running)
    if (rows.isNotEmpty()) Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text("Upload status", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        for ((name, ok, why) in rows) Text(
            (when (ok) { true -> "✅ "; false -> "❌ "; null -> "⏳ " }) + name + " — " + why,
            fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
        )
    }
    val other = last.split(" · ").filter { l -> rows.none { l.startsWith(it.first + ":") } && l.isNotBlank() }
    if (other.isNotEmpty()) Hint(other.joinToString(" · "))
    Button(enabled = !running, modifier = Modifier.fillMaxWidth(), onClick = {
        val fresh = freshProject()
        app.jobs.run(fresh.id, "autopost") // 3.32: resumable; already-posted networks are skipped
        toast(ctx, "Uploading to ${chosen.size + (if (ytDirect && !ytViaBuffer) 1 else 0)} networks…")
    }) { Text("Upload to all automatically", fontWeight = FontWeight.Bold) }
}

/**
 * 3.45: one row per chosen Buffer channel: true = uploaded, false = not uploaded (reason), null = waiting / not tried yet.
 * Built from the last upload's result lines ("Instagram (name): posted") and the uploads saved on the video.
 */
internal fun bufferStatusRows(
    chosen: List<com.videostudio.app.upload.BufferPost.Channel>, last: String,
    uploads: List<com.videostudio.app.data.Upload>, running: Boolean,
): List<Triple<String, Boolean?, String>> {
    val lines = last.split(" · ").map { it.trim() }
    return chosen.map { c ->
        val name = com.videostudio.app.upload.BufferPost.label(c)
        val line = lines.firstOrNull { it.startsWith("$name:") }?.removePrefix("$name:")?.trim()
        val done = uploads.any { it.platform == c.service && it.url.startsWith("buffer:") }
        when {
            done -> Triple(name, true, if (line != null && line != "posted" && line != "already posted") line else "Uploaded")
            running -> Triple(name, null, "Uploading…")
            line != null && line.startsWith("waiting") -> Triple(name, null, line.replaceFirstChar { it.uppercase() })
            line == null -> Triple(name, null, "Not tried yet")
            else -> Triple(name, false, "Not uploaded: $line")
        }
    }.filter { last.isNotBlank() || running || it.second == true }
}

/** 3.31: the one-time Buffer setup: paste the key, Check finds the channels, pick where to post. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BufferSetup(app: App) {
    val ctx = LocalContext.current
    val s = app.settings
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(s.bufferKey) }
    var status by remember { mutableStateOf("") }
    var channels by remember { mutableStateOf(s.bufferChannels) }
    var chosen by remember { mutableStateOf(s.bufferChosen.toSet()) }
    if (channels.isEmpty()) Hint("One-time setup, about 1 minute:\n1. Open Buffer's API page and create a key (tick all permissions).\n2. Paste it below.\n3. Tap Check: your Instagram, Facebook Page and TikTok appear, all ticked.")
    TextButton(onClick = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.videostudio.app.upload.BufferPost.KEY_PAGE))) } }) { Text("1. Open Buffer → Settings → API") }
    OutlinedTextField(value = key, onValueChange = { key = it.trim(); s.bufferKey = key }, label = { Text("2. Buffer API key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    TextButton(enabled = key.isNotBlank(), onClick = {
        status = "Checking…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val b = com.videostudio.app.upload.BufferPost(key)
                val org = b.organizations().firstOrNull() ?: throw IllegalStateException("No Buffer organization on this account.")
                org to b.channels(org.id)
            } }
            r.onSuccess { (org, list) ->
                s.bufferOrgId = org.id; s.bufferChannels = list; channels = list
                if (chosen.none { id -> list.any { it.id == id } }) { chosen = list.filter { it.service in setOf("instagram", "facebook", "tiktok") }.map { it.id }.toSet(); s.bufferChosen = chosen.toList() }
                status = if (list.isEmpty()) "No channels in Buffer yet: connect Instagram, Facebook and TikTok at buffer.com, then Check again." else "Connected in Buffer: " + list.joinToString { com.videostudio.app.upload.BufferPost.label(it) }
            }.onFailure { status = it.message ?: "Could not check." }
        }
    }) { Text("3. Check") }
    if (status.isNotBlank()) Hint(status)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (c in channels) FilterChip(selected = c.id in chosen, onClick = {
            chosen = if (c.id in chosen) chosen - c.id else chosen + c.id; s.bufferChosen = chosen.toList()
        }, label = { Text(com.videostudio.app.upload.BufferPost.label(c), fontSize = 12.sp) })
    }
}

@Composable
private fun AutoPostSetup(app: App) {
    val ctx = LocalContext.current
    val s = app.settings
    val scope = rememberCoroutineScope()
    fun open(url: String) = runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
    var key by remember { mutableStateOf(s.autoPostKey) }
    var status by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf<List<com.videostudio.app.upload.AutoPost.Page>>(emptyList()) }
    var pageId by remember { mutableStateOf(s.autoPostPageId) }
    if (key.isBlank()) Hint("TikTok, Instagram and Facebook only allow automatic uploads through an approved app, so this uses Upload-Post (like Buffer or Metricool): no developer account, one free key. One-time setup, about 2 minutes:\n1. Make a free Upload-Post account and copy your API key.\n2. Paste it below.\n3. Tap Connect accounts and sign in to each network with one click.\n4. Tap Check and choose your Facebook Page.")
    TextButton(onClick = { open(com.videostudio.app.upload.AutoPost.SIGNUP) }) { Text("1. Make a free Upload-Post account") }
    OutlinedTextField(value = key, onValueChange = { key = it.trim(); s.autoPostKey = key }, label = { Text("2. Upload-Post API key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(enabled = key.isNotBlank(), onClick = {
            status = "Opening the sign-in page…"
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { com.videostudio.app.upload.AutoPost(key).connectUrl(s.autoPostProfile) } }
                r.onSuccess { open(it); status = "Sign in to YouTube, Instagram, Facebook and TikTok there, then come back and tap Check." }.onFailure { status = it.message ?: "Could not open the sign-in page." }
            }
        }) { Text("3. Connect accounts") }
        TextButton(enabled = key.isNotBlank(), onClick = {
            status = "Checking…"
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching {
                    val ap = com.videostudio.app.upload.AutoPost(key)
                    ap.connected(s.autoPostProfile) to runCatching { ap.facebookPages(s.autoPostProfile) }.getOrDefault(emptyList())
                } }
                r.onSuccess { (c, pg) -> pages = pg; status = if (c.isEmpty()) "No account connected yet." else "Connected: " + c.joinToString { com.videostudio.app.upload.AutoPost.name(it) } }
                    .onFailure { status = it.message ?: "Could not check." }
            }
        }) { Text("4. Check") }
    }
    if (status.isNotBlank()) Hint(status)
    // 3.50: a Buffer key pasted into the Upload-Post box answers 401 here: offer to move it to Buffer in one tap.
    if (status.contains("401") && key.isNotBlank()) {
        Text("This key was refused by Upload-Post. If it is your Buffer key (from publish.buffer.com → Settings → API), it belongs in the Buffer box.",
            fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = {
            s.bufferKey = key; s.autoPostKey = ""; key = ""
            status = "Moved to Buffer. Go back, open this video again and tap 3. Check in the Buffer box."
        }) { Text("It is my Buffer key: move it to Buffer") }
    }
    if (s.autoPostPageName.isNotBlank()) Hint("Facebook Page: ${s.autoPostPageName}")
    for (pg in pages) Row(verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = pageId == pg.id, onClick = { pageId = pg.id; s.autoPostPageId = pg.id; s.autoPostPageName = pg.name })
        Text(pg.name.ifBlank { pg.id }, fontSize = 14.sp)
    }
    var plats by remember { mutableStateOf(s.autoPostPlatforms.toSet()) }
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (pl in com.videostudio.app.upload.AutoPost.PLATFORMS) FilterChip(selected = pl in plats, onClick = {
            plats = if (pl in plats) plats - pl else plats + pl; s.autoPostPlatforms = com.videostudio.app.upload.AutoPost.PLATFORMS.filter { it in plats }
        }, label = { Text(com.videostudio.app.upload.AutoPost.name(pl), fontSize = 12.sp) })
    }
}


/**
 * 3.36: the video's voice in Hindi, Bangla, Spanish, French and Portuguese. YouTube lets only YouTube Studio add audio
 * languages (no app may), so this makes them ready and opens the right page: Languages -> Add language -> Dub ->
 * upload the file. Viewers then pick their audio language, and YouTube keeps it for their next videos.
 */
@Composable
private fun VoiceLanguages(app: com.videostudio.app.App, p: com.videostudio.app.data.Project) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val dir = p.dir(app.store.root)
    val names = com.videostudio.app.ai.Translate.FIVE.associateWith { com.videostudio.app.ai.Translate.LANGUAGES[it] ?: it }
    var dubs by remember { mutableStateOf(names.keys.filter { java.io.File(dir, "dub_$it.m4a").exists() }) }
    val ytId = runCatching { java.io.File(dir, "yt_languages.txt").readText().trim() }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: p.uploads.lastOrNull { it.platform == "youtube" }?.url?.let { com.videostudio.app.upload.YouTube.idFromUrl(it) }
    Hint(if (ytId != null && java.io.File(dir, "yt_languages.txt").exists()) "✅ YouTube: title, description and subtitles in Hindi, Bangla, Spanish, French, Portuguese and more."
        else "YouTube gets the title, description and subtitles in the 5 languages when it is posted (through Buffer too, once you sign in to YouTube in Settings).")
    Hint(if (dubs.isEmpty()) "Voice: not made yet. It is made by itself after posting, or tap below."
        else "Voice ready in: ${dubs.joinToString { names[it] ?: it }}. On YouTube: open Languages → Add language → Add dub → pick the file for that language. Viewers then choose the audio language (⚙ → Audio track), and YouTube keeps their choice for the next videos.")
    Button(enabled = !app.jobs.isRunning(p.id) && p.video(app.store.root).exists(), modifier = Modifier.fillMaxWidth(), onClick = {
        app.jobs.run(p.id, com.videostudio.app.work.Jobs.KIND_DUBS) { pipeline -> pipeline.makeDubs(app.store.get(p.id) ?: p) }
        toast(ctx, "Recording the voice in 5 languages…")
    }) { Text(if (dubs.isEmpty()) "Make the voice in 5 languages" else "Make them again / missing ones") }
    if (dubs.isNotEmpty()) {
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            dubs = names.keys.filter { java.io.File(dir, "dub_$it.m4a").exists() }
            val uris = ArrayList(dubs.map { code ->
                val named = java.io.File(dir, "voice_${names[code]}.m4a")
                runCatching { java.io.File(dir, "dub_$code.m4a").copyTo(named, overwrite = true) }
                com.videostudio.app.upload.Share.uri(ctx, named)
            })
            val send = Intent(Intent.ACTION_SEND_MULTIPLE).setType("audio/mp4").putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            runCatching { ctx.startActivity(Intent.createChooser(send, "Save the 5 voice files (e.g. to Files or Drive)")) }
        }) { Text("Save / share the ${dubs.size} voice files") }
        if (ytId != null) OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://studio.youtube.com/video/$ytId/translations"))) }
        }) { Text("Open this video's languages in YouTube Studio") }
    }
}
