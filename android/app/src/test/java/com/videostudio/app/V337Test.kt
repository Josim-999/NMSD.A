package com.videostudio.app

import com.videostudio.app.data.SettingsBackup
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 3.37: AI keys survive a reinstall (encrypted backup + Android backup), and the paid key's last try really asks. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V337Test {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun prefs() = ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    @Test fun backupOpensOnlyWithThisAppsKey() {
        val key = SettingsBackup.secret(ctx)
        val data = SettingsBackup.seal(key, JSONObject().put("groq_key", JSONObject().put("t", "s").put("v", "gsk_test")))
        assertFalse("the key is not readable in the file", String(data, Charsets.ISO_8859_1).contains("gsk_test"))
        assertEquals("gsk_test", SettingsBackup.open(key, data)!!.getJSONObject("groq_key").getString("v"))
        assertNull("another phone or app cannot open it", SettingsBackup.open(ByteArray(32) { 7 }, data))
        assertNull(SettingsBackup.open(key, "not a backup at all, just text".toByteArray()))
    }

    @Test fun freshInstallNeverOverwritesTheBackupAndRestoreBringsKeysBack() {
        prefs().edit().clear().commit()
        assertFalse(SettingsBackup.hasKeys(ctx))
        assertFalse("a fresh install must not replace a good backup with an empty one", SettingsBackup.save(ctx))
        prefs().edit().putString("gemini_key", "paid").commit()
        assertFalse("only the paid key: free keys are missing", SettingsBackup.hasFreeKeys(ctx))
        prefs().edit().putString("zai_key", "z1").putString("gemini_free_keys", "f1,f2").putBoolean("music", false)
            .putString("backup_uri", "content://old").putString("cloud_free_jobs", "[]").commit()
        assertTrue(SettingsBackup.hasFreeKeys(ctx))
        val exported = SettingsBackup.export(ctx)
        assertFalse(exported.has("backup_uri") || exported.has("cloud_free_jobs"))
        prefs().edit().clear().commit()
        assertEquals(4, SettingsBackup.import(ctx, exported))
        assertEquals("z1", prefs().getString("zai_key", ""))
        assertEquals("f1,f2", prefs().getString("gemini_free_keys", ""))
        assertFalse(prefs().getBoolean("music", true))
    }

    @Test fun wiredInEverywhere() {
        fun src(p: String) = File("src/main/java/com/videostudio/app/$p").readText()
        assertTrue(src("App.kt").contains("SettingsBackup.watch(this)"))
        // 3.45 (owner): off the front page, kept in Settings.
        assertTrue(!src("ui/HomeScreen.kt").contains("RestoreKeysCard()") && src("ui/SettingsScreen.kt").contains("RestoreKeysCard(alwaysShow = true)"))
        assertTrue(src("work/Pipeline.kt").contains("retryMarked = true") && src("work/Pipeline.kt").contains("Your free AI keys are missing"))
        val manifest = File("src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("@xml/data_extraction_rules") && File("src/main/res/xml/data_extraction_rules.xml").readText().contains("disableIfNoEncryptionCapabilities=\"true\""))
    }
}
