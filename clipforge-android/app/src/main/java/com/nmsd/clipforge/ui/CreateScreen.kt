package com.nmsd.clipforge.ui

import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nmsd.clipforge.MainActivity
import com.nmsd.clipforge.data.Languages
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.ProjectSettings
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.media.CaptionStyles
import com.nmsd.clipforge.media.MediaUtils
import com.nmsd.clipforge.media.YouTubeDownloader
import com.nmsd.clipforge.ui.theme.BrandGradient
import com.nmsd.clipforge.ui.theme.Muted
import com.nmsd.clipforge.ui.theme.Surface2
import com.nmsd.clipforge.ui.theme.Warn
import com.nmsd.clipforge.ui.theme.YtRed
import com.nmsd.clipforge.work.Pipeline

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateScreen(activity: MainActivity, onCreated: (String) -> Unit, onOpenSettings: () -> Unit) {
    val ctx = LocalContext.current
    val cfg by SecureStore.config.collectAsState()
    var mode by rememberSaveable { mutableStateOf("youtube") }
    var link by rememberSaveable { mutableStateOf("") }
    var videoUri by rememberSaveable { mutableStateOf<String?>(null) }
    var videoName by rememberSaveable { mutableStateOf<String?>(null) }
    var s by remember { mutableStateOf(cfg.defaults) }

    val incomingLink by activity.incomingLink
    val incomingVideo by activity.incomingVideo
    LaunchedEffect(incomingLink) { incomingLink?.let { link = it; mode = "youtube"; activity.incomingLink.value = null } }
    LaunchedEffect(incomingVideo) {
        incomingVideo?.let { videoUri = it.toString(); videoName = MediaUtils.displayName(ctx, it) ?: "Shared video"; mode = "file"; activity.incomingVideo.value = null }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            videoUri = uri.toString()
            videoName = MediaUtils.displayName(ctx, uri) ?: "Selected video"
        }
    }

    val linkValid = YouTubeDownloader.isYouTubeUrl(link)
    val canStart = cfg.aiReady && ((mode == "youtube" && linkValid) || (mode == "file" && videoUri != null))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // ---------- header ----------
        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(BrandGradient).padding(20.dp)) {
            Column {
                Text("ClipForge AI", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text("Turn one long video into 10–20 viral Shorts with AI-picked moments, animated captions and motion graphics.",
                    color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
            }
        }

        if (!cfg.aiReady) {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = Warn)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Add your free Gemini API key", fontWeight = FontWeight.Bold)
                        Hint("Takes 30 seconds at aistudio.google.com – no credit card needed.")
                    }
                    TextButton(onClick = onOpenSettings) { Text("Set up") }
                }
            }
        }

        // ---------- source ----------
        SectionCard("1 · Source video", Icons.Filled.Movie) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SelectableChip("▶ YouTube link", mode == "youtube", Modifier.weight(1f)) { mode = "youtube" }
                SelectableChip("⬆ Upload video", mode == "file", Modifier.weight(1f)) { mode = "file" }
            }
            Spacer(Modifier.height(12.dp))
            if (mode == "youtube") {
                OutlinedTextField(
                    value = link, onValueChange = { link = it.trim() },
                    modifier = Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("YouTube video link") },
                    placeholder = { Text("https://youtube.com/watch?v=…") },
                    leadingIcon = { Icon(Icons.Filled.SmartDisplay, null, tint = YtRed) },
                    trailingIcon = {
                        IconButton(onClick = {
                            val cm = ctx.getSystemService(ClipboardManager::class.java)
                            cm.primaryClip?.getItemAt(0)?.text?.toString()?.let { link = it.trim() }
                        }) { Icon(Icons.Filled.ContentPaste, "Paste") }
                    },
                    isError = link.isNotBlank() && !linkValid,
                    supportingText = { if (link.isNotBlank() && !linkValid) Text("That doesn't look like a YouTube link") else Text("Tip: in the YouTube app tap Share → ClipForge AI") },
                )
            } else {
                Box(
                    Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(16.dp)).background(Surface2)
                        .clickable { picker.launch(arrayOf("video/*")) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.FileUpload, null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(videoName ?: "Tap to choose a video from your phone", fontWeight = FontWeight.SemiBold)
                        if (videoName == null) Hint("MP4 / MOV / MKV · up to 2 GB · max ~2-3 hours")
                    }
                }
            }
        }

        // ---------- clips ----------
        SectionCard("2 · Clips", Icons.Filled.Tune) {
            Text("Number of clips: ${s.clipCount}", fontWeight = FontWeight.SemiBold)
            Slider(value = s.clipCount.toFloat(), onValueChange = { s = s.copy(clipCount = it.toInt()) }, valueRange = 5f..20f, steps = 14)
            Text("Clip length: ${s.minClipSec}–${s.maxClipSec} seconds", fontWeight = FontWeight.SemiBold)
            Slider(value = s.maxClipSec.toFloat(), onValueChange = { s = s.copy(maxClipSec = it.toInt(), minClipSec = minOf(s.minClipSec, it.toInt() - 5)) }, valueRange = 15f..60f, steps = 8)
            Hint("YouTube Shorts sweet spot is 25–55s. Max 60s.")
            Spacer(Modifier.height(10.dp))
            Text("Format", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("9:16" to "9:16 Shorts", "4:5" to "4:5 Feed", "1:1" to "1:1", "16:9" to "16:9").forEach { (k, l) ->
                    SelectableChip(l, s.aspect == k, Modifier.weight(1f)) { s = s.copy(aspect = k) }
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = s.customInstructions, onValueChange = { s = s.copy(customInstructions = it) },
                modifier = Modifier.fillMaxWidth(), label = { Text("Extra direction for the AI (optional)") },
                placeholder = { Text("e.g. focus on funny moments, skip the sponsor segment") }, maxLines = 3,
            )
        }

        // ---------- captions ----------
        SectionCard("3 · Captions & language", Icons.Filled.Translate) {
            LanguagePicker(s.captionLanguage) { s = s.copy(captionLanguage = it) }
            Hint("Titles, descriptions and captions are written in this language. Pick a different language than the video to auto-translate the subtitles.")
            Spacer(Modifier.height(12.dp))
            ToggleRow("Animated captions", s.captionsEnabled) { s = s.copy(captionsEnabled = it) }
            if (s.captionsEnabled) {
                Spacer(Modifier.height(8.dp))
                Text("Caption style", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                val previewLang = if (s.captionLanguage == "auto") "en" else s.captionLanguage
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(CaptionStyles.all) { st ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clip(RoundedCornerShape(16.dp))
                                .then(if (st.id == s.captionStyle) Modifier.background(BrandGradient) else Modifier.background(Surface2))
                                .clickable { s = s.copy(captionStyle = st.id) }.padding(6.dp)) {
                            StylePreview(st, s.copy(hookTitle = false, progressBar = false, emojis = false, watermark = ""), previewLang, 110.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(st.name, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Caption position", fontWeight = FontWeight.SemiBold)
                Slider(value = s.captionPosition, onValueChange = { s = s.copy(captionPosition = it) }, valueRange = 0.45f..0.85f)
            }
        }

        // ---------- motion graphics ----------
        SectionCard("4 · Motion graphics", Icons.Filled.Palette) {
            Row {
                Column(Modifier.weight(1f)) {
                    ToggleRow("Hook title card (first 3s)", s.hookTitle) { s = s.copy(hookTitle = it) }
                    ToggleRow("Emoji pops", s.emojis) { s = s.copy(emojis = it) }
                    ToggleRow("Zoom punches", s.zoomPunch) { s = s.copy(zoomPunch = it) }
                    ToggleRow("Smart face reframe", s.smartReframe) { s = s.copy(smartReframe = it) }
                    ToggleRow("Progress bar", s.progressBar) { s = s.copy(progressBar = it) }
                    ToggleRow("End call-to-action", s.endCta) { s = s.copy(endCta = it) }
                }
                Spacer(Modifier.width(10.dp))
                StylePreview(CaptionStyles.byId(s.captionStyle), s, if (s.captionLanguage == "auto") "en" else s.captionLanguage, 120.dp)
            }
            if (s.endCta) OutlinedTextField(s.ctaText, { s = s.copy(ctaText = it.take(30)) }, Modifier.fillMaxWidth(), label = { Text("Call-to-action text") }, singleLine = true)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(s.watermark, { s = s.copy(watermark = it.take(30)) }, Modifier.fillMaxWidth(), label = { Text("Watermark (e.g. @yourchannel)") }, singleLine = true)
        }

        GradientButton("Generate viral clips", Icons.Filled.AutoAwesome, enabled = canStart) {
            SecureStore.update { it.copy(defaults = s.copy(customInstructions = "")) }
            val p = if (mode == "youtube") ProjectRepository.create("youtube", link, null, s, "YouTube video")
            else ProjectRepository.create("file", null, videoUri, s, videoName ?: "Uploaded video")
            Pipeline.start(ctx, p.id)
            Toast.makeText(ctx, "Started! You can leave the app – we'll notify you.", Toast.LENGTH_LONG).show()
            link = ""; videoUri = null; videoName = null
            onCreated(p.id)
        }
        Hint("Uses free tiers: Gemini watches the video and ranks moments; rendering happens on your phone.")
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LanguagePicker(code: String, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val sel = Languages.all.firstOrNull { it.code == code } ?: Languages.all.first()
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = if (sel.code == "auto") "Same as video (auto-detect)" else "${sel.name} · ${sel.native}",
            onValueChange = {}, readOnly = true, label = { Text("Caption & metadata language") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Languages.all.forEach { l ->
                DropdownMenuItem(
                    text = { Text(if (l.code == "auto") "Same as video (auto-detect)" else "${l.name}  ·  ${l.native}") },
                    onClick = { onPick(l.code); open = false },
                )
            }
        }
    }
}

@Suppress("unused") private val unusedMuted = Muted
