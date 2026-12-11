package com.nmsd.clipforge.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.social.SocialShare
import com.nmsd.clipforge.ui.theme.Bad
import com.nmsd.clipforge.ui.theme.Good
import com.nmsd.clipforge.ui.theme.Muted
import com.nmsd.clipforge.ui.theme.YtRed
import com.nmsd.clipforge.youtube.YouTubeAuth
import kotlinx.coroutines.launch

@Composable
fun AccountsScreen() {
    val ctx = LocalContext.current
    val cfg by SecureStore.config.collectAsState()
    val scope = rememberCoroutineScope()
    var clientId by remember { mutableStateOf(cfg.ytClientId) }
    var secret by remember { mutableStateOf(cfg.ytClientSecret) }
    var showSecret by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var guide by remember { mutableStateOf(!cfg.youtubeConnected) }
    var job by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Connected accounts", style = MaterialTheme.typography.headlineMedium)

        SectionCard("YouTube", Icons.Filled.SmartDisplay) {
            if (cfg.youtubeConnected) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(52.dp).clip(CircleShape).background(YtRed)) {
                        if (cfg.ytChannelThumb.isNotBlank()) AsyncImage(cfg.ytChannelThumb, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(cfg.ytChannelTitle.ifBlank { "Your channel" }, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Pill("Connected · uploads enabled", Good)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Default visibility for uploads", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("public" to "Public", "unlisted" to "Unlisted", "private" to "Private").forEach { (k, l) ->
                        SelectableChip(l, cfg.defaultPrivacy == k, Modifier.weight(1f)) { SecureStore.update { it.copy(defaultPrivacy = k) } }
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { YouTubeAuth.signOut() }) { Text("Disconnect", color = Bad) }
            } else {
                Hint("Connect with your own Google Cloud OAuth credentials. Your keys never leave this phone (stored encrypted).")
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(clientId, { clientId = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Client ID") }, placeholder = { Text("xxxx.apps.googleusercontent.com") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(secret, { secret = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Client secret") }, placeholder = { Text("GOCSPX-…") },
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = { IconButton(onClick = { showSecret = !showSecret }) { Icon(if (showSecret) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, null) } })
                error?.let { Spacer(Modifier.height(6.dp)); Text(it, color = Bad, fontSize = 13.sp) }
                Spacer(Modifier.height(12.dp))
                GradientButton(if (busy) "Waiting for Google sign-in…" else "Connect YouTube channel", Icons.Filled.SmartDisplay,
                    enabled = !busy && clientId.endsWith(".apps.googleusercontent.com") && secret.length > 8) {
                    busy = true; error = null
                    job = scope.launch {
                        try { YouTubeAuth.signIn(ctx, clientId, secret) }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Throwable) { error = e.message ?: e.toString() }
                        finally { busy = false }
                    }
                }
                if (busy) TextButton(onClick = { job?.cancel(); busy = false }) { Text("Cancel") }
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("How to get Client ID & Secret", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                IconButton(onClick = { guide = !guide }) { Icon(if (guide) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null) }
            }
            if (guide) {
                val steps = listOf(
                    "Open console.cloud.google.com and create a project (free).",
                    "APIs & Services → Library → enable \"YouTube Data API v3\".",
                    "OAuth consent screen → External → add your Gmail under \"Test users\" (or publish the app).",
                    "Credentials → Create credentials → OAuth client ID → Application type: \"Desktop app\".",
                    "Copy the Client ID and Client secret here and tap Connect.",
                    "Sign in with the Google account that owns your channel and allow access.",
                )
                steps.forEachIndexed { i, s -> Text("${i + 1}. $s", fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp)) }
                Spacer(Modifier.height(6.dp))
                Hint("Must be type Desktop app – it uses a secure 127.0.0.1 redirect. Default quota ≈ 6 uploads/day; request more in Google Cloud if needed.")
                TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://console.cloud.google.com/apis/credentials"))) }) {
                    Text("Open Google Cloud Console")
                }
            }
        }

        SectionCard("Other platforms", Icons.Filled.Share) {
            Hint("TikTok, Instagram, Facebook and others don't offer self-serve upload APIs for personal apps, so ClipForge hands each clip straight to the installed app's composer with your caption copied.")
            Spacer(Modifier.height(10.dp))
            SocialShare.platforms.filter { !it.directApi }.forEach { pl ->
                val installed = SocialShare.isInstalled(ctx, pl.pkg)
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(pl.color)))
                    Spacer(Modifier.width(10.dp))
                    Text(pl.name, Modifier.weight(1f))
                    if (installed) Pill("Ready · 1-tap share", Good) else Pill("App not installed", Muted)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Suppress("unused") private val mono = FontFamily.Monospace
