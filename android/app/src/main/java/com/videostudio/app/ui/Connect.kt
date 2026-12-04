package com.videostudio.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.videostudio.app.App
import com.videostudio.app.MainActivity
import com.videostudio.app.upload.AutoPost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 3.32 (owner): "Sign in, choose the account, done." No key fields anywhere: the posting service's key is built into the
 * app. One Sign in button opens the one-click sign-in page for YouTube, Instagram, Facebook and TikTok; it comes back to
 * the app by itself (shortsstudio://connected), the app checks what is connected, shows each account, and picks the
 * Facebook Page (or lets the owner choose when there are several).
 */
@Composable
fun ConnectAccounts(app: App) {
    val ctx = LocalContext.current
    val s = app.settings
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf(s.autoPostAccounts) }
    var pages by remember { mutableStateOf<List<AutoPost.Page>>(emptyList()) }
    var pageId by remember { mutableStateOf(s.autoPostPageId) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var awaiting by remember { mutableStateOf(false) }
    val ready = s.autoPostKey.isNotBlank()

    fun check() {
        if (!ready) return
        busy = true; status = "Checking your accounts…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching {
                val ap = AutoPost(s.autoPostKey)
                ap.accounts(s.autoPostProfile) to runCatching { ap.facebookPages(s.autoPostProfile) }.getOrDefault(emptyList())
            } }
            busy = false
            r.onSuccess { (a, pg) ->
                accounts = a; s.autoPostAccounts = a; pages = pg
                AutoPostChoice.onlyPage(pg, pageId)?.let { only -> pageId = only.id; s.autoPostPageId = only.id; s.autoPostPageName = only.name }
                status = when {
                    a.isEmpty() -> "Nothing connected yet. Tap Sign in."
                    pg.size > 1 && pageId.isBlank() -> "Choose your Facebook Page below."
                    else -> "Ready. Uploads go to your connected accounts."
                }
            }.onFailure { status = "Could not reach the sign-in service (${it.message?.take(120)}). Check your internet and try again." }
        }
    }

    fun signIn() {
        if (!ready) return
        busy = true; status = "Opening sign-in…"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { AutoPost(s.autoPostKey).connectUrl(s.autoPostProfile, RETURN_LINK) } }
            busy = false
            r.onSuccess { url ->
                awaiting = true
                status = "Sign in to each network and choose your account or Page. You come back here by yourself."
                runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            }.onFailure { status = "Could not open sign-in (${it.message?.take(120)}). Try again." }
        }
    }

    // Back from the sign-in page: by the return link, or simply by switching back to the app.
    val back by MainActivity.returns.collectAsState()
    LaunchedEffect(back) { if (back?.first == "connected") { awaiting = false; check() } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME && awaiting) { awaiting = false; check() }
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(Unit) { if (ready) check() }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!ready) {
            Hint("Sign-in is not switched on in this copy of the app. Install the latest Shorts Studio APK.", Danger)
            return@Column
        }
        if (accounts.isEmpty()) Hint("Sign in once to YouTube, Instagram, Facebook and TikTok. Then every video uploads to all of them with one tap. You never type a key or a password into Shorts Studio.")
        for (pl in AutoPost.PLATFORMS) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            val on = AutoPostChoice.isConnected(pl, accounts.keys)
            val who = accounts.entries.firstOrNull { it.key.equals(pl, true) }?.value.orEmpty()
            Column(Modifier.weight(1f)) {
                Text((if (on) "✓ " else "○ ") + AutoPost.name(pl), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (on) Good else Muted)
                if (on && who.isNotBlank()) Text(who, fontSize = 12.sp, color = Muted)
                if (pl == "facebook" && on && s.autoPostPageName.isNotBlank()) Text("Page: ${s.autoPostPageName}", fontSize = 12.sp, color = Muted)
            }
            if (!on) TextButton(enabled = !busy, onClick = { signIn() }) { Text("Sign in") }
        }
        Button(enabled = !busy, onClick = { signIn() }, modifier = Modifier.fillMaxWidth()) {
            Text(if (accounts.isEmpty()) "Sign in" else "Sign in / switch account", fontWeight = FontWeight.Bold)
        }
        if (status.isNotBlank()) Hint(status)
        if (pages.size > 1) {
            Text("Choose your Facebook Page", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            for (pg in pages) Row(verticalAlignment = Alignment.CenterVertically) {
                RadioButton(selected = pageId == pg.id, onClick = { pageId = pg.id; s.autoPostPageId = pg.id; s.autoPostPageName = pg.name })
                Text(pg.name.ifBlank { pg.id }, fontSize = 14.sp)
            }
        }
        if (accounts.isNotEmpty()) {
            var plats by remember { mutableStateOf(s.autoPostPlatforms.toSet()) }
            Text("Upload to", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (pl in AutoPost.PLATFORMS) FilterChip(selected = pl in plats, onClick = {
                    plats = if (pl in plats) plats - pl else plats + pl; s.autoPostPlatforms = AutoPost.PLATFORMS.filter { it in plats }
                }, label = { Text(AutoPost.name(pl), fontSize = 12.sp) })
            }
            Hint("Upload-Post connects the accounts (approved by Meta, TikTok and Google). Free plan: 10 uploads a month; TikTok needs a paid plan.")
        }
    }
}

/** Where the sign-in page sends the owner afterwards (handled by MainActivity). */
const val RETURN_LINK = "shortsstudio://connected"
