package com.nmsd.clipforge.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.media.CaptionStyles
import com.nmsd.clipforge.media.MediaUtils
import com.nmsd.clipforge.social.SocialShare
import com.nmsd.clipforge.ui.theme.BrandGradient
import com.nmsd.clipforge.ui.theme.Muted
import com.nmsd.clipforge.ui.theme.Surface2
import com.nmsd.clipforge.ui.theme.YtRed
import com.nmsd.clipforge.work.Pipeline
import com.nmsd.clipforge.work.UploadWorker
import java.io.File
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ClipScreen(pid: String, cid: String, onBack: () -> Unit, onOpenAccounts: () -> Unit) {
    val ctx = LocalContext.current
    val projects by ProjectRepository.projects.collectAsState()
    val cfg by SecureStore.config.collectAsState()
    val p = projects.firstOrNull { it.id == pid }
    val c = p?.clips?.firstOrNull { it.id == cid }
    if (p == null || c == null) { onBack(); return }
    val file = c.outputPath?.let(::File)

    var title by rememberSaveable(cid) { mutableStateOf(c.title) }
    var desc by rememberSaveable(cid) { mutableStateOf(defaultDescription(p, c)) }
    var tags by rememberSaveable(cid) { mutableStateOf(c.hashtags.joinToString(", ")) }
    var privacy by rememberSaveable { mutableStateOf(cfg.defaultPrivacy) }
    var schedule by rememberSaveable { mutableStateOf("now") }
    var kids by rememberSaveable { mutableStateOf(false) }
    var restyle by rememberSaveable(cid) { mutableStateOf(c.styleOverride ?: p.settings.captionStyle) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
            Text("Clip #${c.index}", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            ScoreBadge(c.score)
        }

        // ---------- player ----------
        if (file != null && file.exists() && c.renderStatus == "done") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                VideoPlayer(file, Modifier.fillMaxWidth(0.72f).aspectRatio(
                    when (p.settings.aspect) { "1:1" -> 1f; "16:9" -> 16f / 9f; "4:5" -> 0.8f; else -> 9f / 16f }
                ).clip(RoundedCornerShape(20.dp)))
            }
        } else {
            SectionCard { Text(if (c.renderStatus == "rendering") "Rendering… " else "Clip is not rendered yet (${c.renderStatus})") }
        }

        // ---------- why ----------
        SectionCard("Why this can go viral", Icons.Filled.Insights) {
            Text(c.reason.ifBlank { "Picked by AI for its hook and payoff." }, fontSize = 14.sp)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(c.type.replace('_', ' ').ifBlank { "highlight" }, MaterialTheme.colorScheme.secondary)
                Pill("${fmtDuration(c.start)} → ${fmtDuration(c.end)}", Muted)
                Pill("Hook: ${c.hook}", MaterialTheme.colorScheme.primary)
            }
        }

        // ---------- metadata ----------
        SectionCard("Title & description") {
            OutlinedTextField(title, { title = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("Title (${title.length}/100)") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(desc, { desc = it }, Modifier.fillMaxWidth().heightIn(min = 120.dp), label = { Text("Description") })
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(tags, { tags = it }, Modifier.fillMaxWidth(), label = { Text("Tags (comma separated)") })
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                ProjectRepository.updateClip(pid, cid) { it.copy(title = title, hashtags = parseTags(tags)) }
                Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
            }) { Text("Save changes") }
        }

        // ---------- YouTube upload ----------
        SectionCard("Upload to YouTube", Icons.Filled.CloudUpload) {
            if (!cfg.youtubeConnected) {
                Hint("Connect your YouTube channel with your Client ID & Client Secret first.")
                Spacer(Modifier.height(8.dp))
                GradientButton("Connect YouTube") { onOpenAccounts() }
            } else {
                Text("Channel: ${cfg.ytChannelTitle}", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { (k, l) ->
                        SelectableChip(l, privacy == k, Modifier.weight(1f)) { privacy = k }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("When", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("now" to "Now", "3h" to "In 3 hours", "tonight" to "Today 7 PM", "tomorrow" to "Tomorrow 7 PM").forEach { (k, l) ->
                        SelectableChip(l, schedule == k) { schedule = k }
                    }
                }
                if (schedule != "now") Hint("Scheduled videos are uploaded as private and go public automatically at that time.")
                ToggleRow("Made for kids", kids) { kids = it }
                Spacer(Modifier.height(8.dp))
                when (c.upload.status) {
                    "uploading", "queued" -> {
                        Text(if (c.upload.status == "queued") "Queued…" else "Uploading ${(c.upload.progress * 100).toInt()}%")
                        LinearProgressIndicator(progress = { c.upload.progress }, modifier = Modifier.fillMaxWidth())
                    }
                    "done" -> {
                        Pill("✓ Uploaded", com.nmsd.clipforge.ui.theme.Good)
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://youtube.com/shorts/${c.upload.videoId}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }) { Icon(Icons.Filled.OpenInNew, null); Spacer(Modifier.width(6.dp)); Text("Open on YouTube") }
                    }
                    else -> {
                        if (c.upload.status == "failed") Text(c.upload.error ?: "Upload failed", color = com.nmsd.clipforge.ui.theme.Bad, fontSize = 13.sp)
                        GradientButton(if (c.upload.status == "failed") "Retry upload" else "Upload this Short", Icons.Filled.CloudUpload, enabled = c.renderStatus == "done") {
                            ProjectRepository.updateClip(pid, cid) { it.copy(title = title, hashtags = parseTags(tags)) }
                            UploadWorker.enqueue(ctx, UploadWorker.Request(
                                pid, cid, title, desc, parseTags(tags), privacy, publishAt(schedule), kids,
                                c.captionLanguage?.takeIf { it != "auto" } ?: p.detectedLanguage,
                            ))
                        }
                    }
                }
            }
        }

        // ---------- other platforms ----------
        if (file != null && c.renderStatus == "done") SectionCard("Post to other platforms", Icons.Filled.Share) {
            Hint("Opens the app's composer with this clip; the caption is copied – just paste.")
            Spacer(Modifier.height(10.dp))
            val caption = title + "\n\n" + parseTags(tags).joinToString(" ") { "#$it" }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SocialShare.platforms.filter { !it.directApi && (SocialShare.isInstalled(ctx, it.pkg)) }.forEach { pl ->
                    PlatformChip(pl.name, Color(pl.color)) { SocialShare.share(ctx, file, caption, pl.pkg) }
                }
                PlatformChip("More…", Surface2) { SocialShare.share(ctx, file, caption, null) }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                val uri = MediaUtils.saveToGallery(ctx, file, title)
                Toast.makeText(ctx, if (uri != null) "Saved to Movies/ClipForge" else "Could not save", Toast.LENGTH_SHORT).show()
            }) { Icon(Icons.Filled.Download, null); Spacer(Modifier.width(6.dp)); Text("Save to gallery") }
        }

        // ---------- restyle ----------
        SectionCard("Change caption style", Icons.Filled.AutoFixHigh) {
            val lang = c.captionLanguage?.takeIf { it != "auto" } ?: p.detectedLanguage ?: "en"
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(CaptionStyles.all) { st ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clip(RoundedCornerShape(14.dp))
                            .then(if (st.id == restyle) Modifier.background(BrandGradient) else Modifier.background(Surface2))
                            .clickable { restyle = st.id }.padding(6.dp)) {
                        StylePreview(st, p.settings.copy(hookTitle = false, progressBar = false, emojis = false, watermark = ""), lang, 90.dp)
                        Text(st.name, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(enabled = c.renderStatus != "rendering", onClick = {
                ProjectRepository.updateClip(pid, cid) { it.copy(styleOverride = restyle, renderStatus = "pending") }
                Pipeline.rerender(ctx, pid, cid)
                Toast.makeText(ctx, "Re-rendering with ${CaptionStyles.byId(restyle).name}…", Toast.LENGTH_SHORT).show()
            }) { Text("Re-render clip") }
        }

        // ---------- transcript ----------
        if (c.captions.isNotEmpty()) SectionCard("Captions", Icons.Filled.Subtitles) {
            Text(c.captions.joinToString(" ") { l -> l.words.joinToString(" ") { it.text } }, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun parseTags(s: String) = s.split(',', ' ', '#').map { it.trim() }.filter { it.isNotBlank() }.distinct()

private fun publishAt(k: String): String? {
    val now = ZonedDateTime.now()
    val t = when (k) {
        "3h" -> now.plusHours(3)
        "tonight" -> now.withHour(19).withMinute(0).withSecond(0).let { if (it.isBefore(now.plusMinutes(20))) it.plusDays(1) else it }
        "tomorrow" -> now.plusDays(1).withHour(19).withMinute(0).withSecond(0)
        else -> return null
    }
    return t.withNano(0).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)
}

@Composable
private fun PlatformChip(name: String, color: Color, onClick: () -> Unit) {
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Surface2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(8.dp))
        Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun VideoPlayer(file: File, modifier: Modifier) {
    val ctx = LocalContext.current
    val player = remember(file) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare(); playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(factory = { PlayerView(it).apply { this.player = player; setBackgroundColor(android.graphics.Color.BLACK) } }, modifier = modifier)
}

@Suppress("unused") private val ytRed = YtRed
