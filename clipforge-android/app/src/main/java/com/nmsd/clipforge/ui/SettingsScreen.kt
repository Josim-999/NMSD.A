package com.nmsd.clipforge.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Box
import com.nmsd.clipforge.ai.GeminiClient
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.media.YouTubeDownloader
import com.nmsd.clipforge.ui.theme.Bad
import com.nmsd.clipforge.ui.theme.Good
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val cfg by SecureStore.config.collectAsState()
    val scope = rememberCoroutineScope()
    var gemini by remember { mutableStateOf(cfg.geminiKey) }
    var model by remember { mutableStateOf(cfg.geminiModel) }
    var groq by remember { mutableStateOf(cfg.groqKey) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var menu by remember { mutableStateOf(false) }
    var testMsg by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var engineMsg by remember { mutableStateOf<String?>(null) }

    fun open(url: String) = ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        SectionCard("AI brain · Google Gemini (free)", Icons.Filled.AutoAwesome) {
            Hint("Gemini watches the full video (picture + sound), finds viral moments, writes titles, hashtags and multilingual captions. The free tier is enough for several videos a day.")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(gemini, { gemini = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Gemini API key") }, visualTransformation = PasswordVisualTransformation())
            TextButton(onClick = { open("https://aistudio.google.com/apikey") }) { Text("Get a free key at aistudio.google.com →") }
            Box {
                OutlinedTextField(model, { model = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Model") })
                DropdownMenu(menu, { menu = false }) {
                    models.forEach { m -> DropdownMenuItem(text = { Text(m) }, onClick = { model = m; menu = false }) }
                }
            }
            Hint("Default ${SecureStore.DEFAULT_MODEL}. Tap \"Test & list models\" to pick any newer free Gemini model.")
            Spacer(Modifier.height(8.dp))
            Row {
                OutlinedButton(onClick = {
                    SecureStore.update { it.copy(geminiKey = gemini, geminiModel = model.ifBlank { SecureStore.DEFAULT_MODEL }) }
                    testMsg = null
                    scope.launch {
                        testMsg = try {
                            models = GeminiClient(gemini, model).listModels()
                            menu = models.isNotEmpty()
                            true to "Key works ✓ – ${models.size} models available"
                        } catch (e: Throwable) { false to (e.message ?: "Failed") }
                    }
                }) { Text("Test & list models") }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(onClick = {
                    SecureStore.update { it.copy(geminiKey = gemini, geminiModel = model.ifBlank { SecureStore.DEFAULT_MODEL }, groqKey = groq) }
                    Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
                }) { Text("Save") }
            }
            testMsg?.let { (ok, m) -> Text(m, color = if (ok) Good else Bad, fontSize = 13.sp) }
        }

        SectionCard("Precise word timing · Groq Whisper (optional, free)", Icons.Filled.GraphicEq) {
            Hint("Adds Whisper-large-v3 word-level timestamps for frame-perfect karaoke captions. Without it Gemini transcribes the captions.")
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(groq, { groq = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Groq API key (optional)") }, visualTransformation = PasswordVisualTransformation())
            Row {
                TextButton(onClick = { open("https://console.groq.com/keys") }) { Text("Get a free key →") }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { SecureStore.update { it.copy(groqKey = groq) }; Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show() }) { Text("Save") }
            }
        }

        SectionCard("YouTube downloader engine", Icons.Filled.Build) {
            Hint("YouTube changes often. If a link stops downloading, update the built-in yt-dlp engine.")
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = {
                engineMsg = "Updating…"
                scope.launch { engineMsg = try { "Engine: " + YouTubeDownloader.updateEngine(ctx) } catch (e: Throwable) { "Update failed: ${e.message}" } }
            }) { Text("Update yt-dlp") }
            engineMsg?.let { Text(it, fontSize = 13.sp) }
        }

        SectionCard("About", Icons.Filled.Info) {
            Text("ClipForge AI 1.0", fontSize = 14.sp)
            Hint("Only clip videos you own or have permission to reuse. Rendering is done on-device with Media3; your API keys are stored encrypted with Android Keystore.")
        }
        Spacer(Modifier.height(20.dp))
    }
}
