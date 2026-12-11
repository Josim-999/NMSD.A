package com.nmsd.clipforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.nmsd.clipforge.data.Project
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.ProjectStatus
import com.nmsd.clipforge.ui.theme.Bad
import com.nmsd.clipforge.ui.theme.Good
import com.nmsd.clipforge.ui.theme.Muted
import com.nmsd.clipforge.ui.theme.Surface2

@Composable
fun ProjectsScreen(onOpen: (String) -> Unit) {
    val projects by ProjectRepository.projects.collectAsState()
    if (projects.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Filled.Movie, null, tint = Muted, modifier = Modifier.size(56.dp))
                Spacer(Modifier.height(10.dp))
                Text("No clips yet", style = MaterialTheme.typography.titleMedium)
                Hint("Paste a YouTube link on the Create tab to get started.")
            }
        }
        return
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Your projects", style = MaterialTheme.typography.headlineMedium) }
        items(projects, key = { it.id }) { p -> ProjectCard(p) { onOpen(p.id) } }
    }
}

@Composable
fun ProjectCard(p: Project, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(110.dp).height(64.dp).clip(RoundedCornerShape(12.dp)).background(Surface2)) {
                val thumb = p.thumbnailUrl ?: p.clips.firstOrNull { it.outputPath != null }?.outputPath?.let { java.io.File(it) }
                if (thumb != null) AsyncImage(thumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.title, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                val done = p.clips.count { it.renderStatus == "done" }
                when (p.status) {
                    ProjectStatus.DONE -> Pill("$done clips ready", Good)
                    ProjectStatus.FAILED -> Pill(p.statusText, Bad)
                    else -> {
                        Hint(p.statusText)
                        Spacer(Modifier.height(4.dp))
                        LinearProgressIndicator(progress = { p.progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
