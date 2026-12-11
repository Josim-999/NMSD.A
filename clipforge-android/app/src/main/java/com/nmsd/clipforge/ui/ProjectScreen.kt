package com.nmsd.clipforge.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import com.nmsd.clipforge.data.Clip
import com.nmsd.clipforge.data.Project
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.ProjectStatus
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.social.SocialShare
import com.nmsd.clipforge.ui.theme.Bad
import com.nmsd.clipforge.ui.theme.Good
import com.nmsd.clipforge.ui.theme.Muted
import com.nmsd.clipforge.ui.theme.Surface2
import com.nmsd.clipforge.ui.theme.YtRed
import com.nmsd.clipforge.work.Pipeline
import com.nmsd.clipforge.work.UploadWorker
import java.io.File

@Composable
fun ProjectScreen(id: String, onBack: () -> Unit, onOpenClip: (String, String) -> Unit, onOpenAccounts: () -> Unit) {
    val ctx = LocalContext.current
    val projects by ProjectRepository.projects.collectAsState()
    val cfg by SecureStore.config.collectAsState()
    val p = projects.firstOrNull { it.id == id } ?: run { onBack(); return }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmUploadAll by remember { mutableStateOf(false) }
    val running = p.status !in setOf(ProjectStatus.DONE, ProjectStatus.FAILED)
    val clips = p.clips.sortedByDescending { it.score }
    val ready = clips.filter { it.renderStatus == "done" && it.upload.status != "done" }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                Text(p.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, "Delete", tint = Muted) }
            }
        }
        item { StatusCard(p, running, onResume = { Pipeline.start(ctx, p.id) }, onStop = { Pipeline.cancel(ctx) }) }
        if (p.summary != null) item {
            SectionCard {
                Text(p.summary, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.contentType?.let { Pill(it, MaterialTheme.colorScheme.secondary) }
                    p.detectedLanguage?.let { Pill("Spoken: " + com.nmsd.clipforge.data.Languages.name(it), MaterialTheme.colorScheme.primary) }
                    if (p.durationSec > 0) Pill(fmtDuration(p.durationSec), Muted)
                }
            }
        }
        if (ready.isNotEmpty()) item {
            GradientButton("Upload all ${ready.size} clips to YouTube", Icons.Filled.CloudUpload) {
                if (!cfg.youtubeConnected) onOpenAccounts() else confirmUploadAll = true
            }
        }
        items(clips, key = { it.id }) { c -> ClipCard(p, c, onClick = { onOpenClip(p.id, c.id) }, onOpenAccounts = onOpenAccounts) }
        item { Spacer(Modifier.height(24.dp)) }
    }

    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete project?") }, text = { Text("All rendered clips of this project will be deleted from the app.") },
        confirmButton = { TextButton(onClick = { if (running) Pipeline.cancel(ctx); ProjectRepository.delete(p.id); confirmDelete = false; onBack() }) { Text("Delete", color = Bad) } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
    if (confirmUploadAll) AlertDialog(
        onDismissRequest = { confirmUploadAll = false },
        title = { Text("Upload ${ready.size} Shorts?") },
        text = { Text("They will be uploaded one by one to ${cfg.ytChannelTitle.ifBlank { "your channel" }} as ${cfg.defaultPrivacy}. New Google Cloud projects allow about 6 uploads per day by default.") },
        confirmButton = {
            TextButton(onClick = {
                ready.forEach { c -> UploadWorker.enqueue(ctx, uploadRequest(p, c, cfg.defaultPrivacy, null)) }
                confirmUploadAll = false
                Toast.makeText(ctx, "Upload queue started", Toast.LENGTH_SHORT).show()
            }) { Text("Upload") }
        },
        dismissButton = { TextButton(onClick = { confirmUploadAll = false }) { Text("Cancel") } },
    )
}

fun defaultDescription(p: Project, c: Clip): String = buildString {
    append(c.description.trim())
    if (p.sourceType == "youtube" && p.sourceUrl != null && SecureStore.config.value.ytChannelId.isNotBlank()) {
        append("\n\n🎬 Full video: ").append(p.sourceUrl)
    }
    append("\n\n").append(c.hashtags.joinToString(" ") { "#$it" })
}

fun uploadRequest(p: Project, c: Clip, privacy: String, publishAt: String?) = UploadWorker.Request(
    p.id, c.id, c.title, defaultDescription(p, c), c.hashtags, privacy, publishAt, false,
    c.captionLanguage?.takeIf { it != "auto" } ?: p.detectedLanguage,
)

@Composable
private fun StatusCard(p: Project, running: Boolean, onResume: () -> Unit, onStop: () -> Unit) {
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (running) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 3.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(p.statusText, fontWeight = FontWeight.Bold)
                if (p.error != null) Text(p.error, color = Bad, fontSize = 13.sp)
            }
            if (running) IconButton(onClick = onStop) { Icon(Icons.Filled.Stop, "Stop") }
            else if (p.status == ProjectStatus.FAILED || p.clips.any { it.renderStatus != "done" }) {
                OutlinedButton(onClick = onResume) { Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(4.dp)); Text("Resume") }
            }
        }
        if (running) { Spacer(Modifier.height(10.dp)); LinearProgressIndicator(progress = { p.progress }, modifier = Modifier.fillMaxWidth()) }
        if (running) { Spacer(Modifier.height(6.dp)); Hint("Keep your phone charged; you can leave the app – processing continues in the background.") }
    }
}

@Composable
fun ClipCard(p: Project, c: Clip, onClick: () -> Unit, onOpenAccounts: () -> Unit) {
    val ctx = LocalContext.current
    val cfg by SecureStore.config.collectAsState()
    Card(Modifier.fillMaxWidth().clickable(enabled = c.renderStatus == "done", onClick = onClick), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(12.dp)) {
            Box(Modifier.width(92.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp)).background(Surface2), contentAlignment = Alignment.Center) {
                if (c.outputPath != null && c.renderStatus == "done") {
                    AsyncImage(
                        ImageRequest.Builder(ctx).data(File(c.outputPath)).videoFrameMillis(1500).decoderFactory(VideoFrameDecoder.Factory()).build(),
                        null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                    Icon(Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(32.dp))
                } else if (c.renderStatus == "rendering") CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
                else Text("#${c.index}", color = Muted, fontWeight = FontWeight.Bold)
                ScoreBadge(c.score, Modifier.align(Alignment.TopStart).padding(4.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(c.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(fmtDuration(c.duration), Muted)
                    if (c.type.isNotBlank()) Pill(c.type.replace('_', ' '), MaterialTheme.colorScheme.secondary)
                }
                Spacer(Modifier.height(4.dp))
                Text("${fmtDuration(c.start)} → ${fmtDuration(c.end)}", color = Muted, fontSize = 12.sp)
                if (c.reason.isNotBlank()) Text(c.reason, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (c.renderStatus == "failed") Text("Render failed: ${c.renderError}", color = Bad, fontSize = 12.sp, maxLines = 2)
                Spacer(Modifier.height(8.dp))
                if (c.renderStatus == "done") Row(verticalAlignment = Alignment.CenterVertically) {
                    UploadStatus(c)
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        SocialShare.share(ctx, File(c.outputPath!!), c.title + "\n\n" + c.hashtags.joinToString(" ") { "#$it" }, null)
                    }) { Icon(Icons.Filled.Share, "Share") }
                    if (c.upload.status !in setOf("done", "uploading", "queued")) IconButton(onClick = {
                        if (!cfg.youtubeConnected) onOpenAccounts()
                        else { UploadWorker.enqueue(ctx, uploadRequest(p, c, cfg.defaultPrivacy, null)); Toast.makeText(ctx, "Uploading to YouTube…", Toast.LENGTH_SHORT).show() }
                    }) { Icon(Icons.Filled.CloudUpload, "Upload to YouTube", tint = YtRed) }
                }
                if (c.renderStatus == "failed") TextButton(onClick = { Pipeline.rerender(ctx, p.id, c.id) }) { Text("Retry render") }
            }
        }
    }
}

@Composable
fun UploadStatus(c: Clip) {
    when (c.upload.status) {
        "queued" -> Pill("Queued", Muted)
        "uploading" -> Pill("Uploading ${(c.upload.progress * 100).toInt()}%", YtRed)
        "done" -> Pill("✓ On YouTube", Good)
        "failed" -> Pill("Upload failed", Bad)
        else -> {}
    }
}
