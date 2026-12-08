package com.videostudio.app.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.unit.dp
import com.videostudio.app.data.KeysFile
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import com.videostudio.app.data.SettingsBackup

/**
 * 3.37: shown when the app has no AI keys (a fresh install or a reinstall). One tap opens the phone's file picker in
 * Download/VideoStudio; picking VideoStudio-settings.vsbak brings every key and setting back.
 */
@Composable
fun RestoreKeysCard(alwaysShow: Boolean = false, onRestored: () -> Unit = {}) {
    val ctx = LocalContext.current
    var missing by remember { mutableStateOf(!SettingsBackup.hasFreeKeys(ctx)) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val n = SettingsBackup.restore(ctx, uri)
        if (n == null) Toast.makeText(ctx, "No keys found in that file. Pick the keys file you filled in, or your .vsbak backup. If the keys file is still empty, open the links inside it and paste a key first.", Toast.LENGTH_LONG).show()
        else {
            Toast.makeText(ctx, "Restored $n key(s)/setting(s): you are set.", Toast.LENGTH_LONG).show()
            missing = !SettingsBackup.hasFreeKeys(ctx)
            onRestored()
        }
    }
    if (!missing && !alwaysShow) return
    Section(if (missing) "🔑 Your free AI keys are missing" else "🔑 Settings backup") {
        Hint(
            if (missing) "Installing the app again deletes its settings, so scripts can fail with \"no AI could write\". " +
                "This button accepts either your saved backup (Download/VideoStudio/${SettingsBackup.FILE}) OR the keys file you filled in " +
                "(VideoStudio-keys.txt). No backup and no keys yet? Tap \"Make / refresh the keys file\" below, open the links in it, paste " +
                "your own free keys, then Import it. One free Gemini key is enough to start."
            else "Your keys and settings are saved by themselves (encrypted) in Download/VideoStudio/${SettingsBackup.FILE}, " +
                "so they come back after a reinstall: open this and pick that file."
        )
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            runCatching { pick.launch(arrayOf("*/*")) }
        }) { Text("Restore my keys and settings", fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(14.dp))
        KeysFileButtons(onImported = { missing = !SettingsBackup.hasFreeKeys(ctx); onRestored() })
    }
}

/**
 * 3.43: "take back an update" — go back to a previous version. Each version the app runs is saved in
 * Download/VideoStudio/versions; this lists the earlier ones and reinstalls one on a tap. Android asks to uninstall the
 * newer one first; keys are backed up (3.37), so restore them afterwards.
 */
@Composable
fun PreviousVersionsCard() {
    val ctx = LocalContext.current
    val all = remember { com.videostudio.app.data.ApkArchive.versions(ctx) }
    val current = remember { com.videostudio.app.data.ApkArchive.currentCodeOf(ctx) }
    val older = all.filter { it.code != current }
    if (older.isEmpty()) return
    Section("⏪ Go back to a previous version") {
        Hint(
            "Every version you install is saved in Download/VideoStudio/versions. To go back, tap one below. Android will " +
                "ask you to confirm and, because that version is older, to uninstall this one first — that is normal, and your " +
                "keys are safely backed up, so after it installs just tap \"Restore my keys and settings\" above. The first time, " +
                "Android may ask you to allow installing apps from Video Studio.",
        )
        for (v in older) {
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                if (!com.videostudio.app.data.ApkArchive.openForInstall(ctx, v))
                    Toast.makeText(ctx, "Could not open it. In your Files app, open Download/VideoStudio/versions and tap VideoStudio-${v.name}.apk.", Toast.LENGTH_LONG).show()
            }) { Text("Install version ${v.name}") }
            Spacer(Modifier.height(6.dp))
        }
    }
}

/**
 * 3.38: a plain keys file you fill in once with your own free keys and import (Download/VideoStudio/VideoStudio-keys.txt).
 * "Make/refresh" writes the template (with any keys already on this phone); "Import" reads a filled-in file.
 */
@Composable
fun KeysFileButtons(onImported: () -> Unit = {}) {
    val ctx = LocalContext.current
    val importFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { ctx.contentResolver.openInputStream(uri)!!.use { String(it.readBytes()) } }.getOrNull()
        val n = text?.let { KeysFile.import(ctx, it) }
        if (n == null || n == 0) Toast.makeText(ctx, "No keys found in that file. Paste a key after the equals sign and save it first.", Toast.LENGTH_LONG).show()
        else { Toast.makeText(ctx, "Imported $n key(s).", Toast.LENGTH_LONG).show(); SettingsBackup.save(ctx); onImported() }
    }
    Hint("Prefer a file? Make the keys file, open each link inside it, paste your own free keys, then import it here.")
    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
        val uri = com.videostudio.app.data.KeysFileWriter.write(ctx)
        if (uri == null) Toast.makeText(ctx, "Could not write the file.", Toast.LENGTH_LONG).show()
        else runCatching {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setDataAndType(uri, "text/plain").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }.onFailure { Toast.makeText(ctx, "Saved to Download/VideoStudio/${com.videostudio.app.data.KeysFileWriter.FILE}", Toast.LENGTH_LONG).show() }
    }) { Text("Make / refresh the keys file") }
    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { runCatching { importFile.launch(arrayOf("*/*")) } }) {
        Text("Import keys from a file")
    }
}
