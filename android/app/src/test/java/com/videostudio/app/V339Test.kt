package com.videostudio.app

import com.videostudio.app.data.KeysFile
import com.videostudio.app.data.SettingsBackup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/** 3.39: Restore/Import accept the keys file too (the screenshot error), and Pollinations keyless sends a referrer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V339Test {
    private val ctx get() = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun prefs() = ctx.getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

    @Test fun restoreTakesTheFilledKeysFileNotOnlyTheVsbak() {
        prefs().edit().clear().commit()
        // A filled-in keys file (plain text), written to a temp uri the content resolver can read.
        val text = "gemini_free_keys = AIzaTESTkey11111111111111111111\ngroq_key = gsk_abc\n"
        val tmp = File(ctx.cacheDir, "VideoStudio-keys.txt").apply { writeText(text) }
        // restore() reads bytes; a file:// uri the content resolver can open feeds the same code path.
        val n = SettingsBackup.restore(ctx, android.net.Uri.fromFile(tmp))
        assertEquals(2, n)
        assertEquals("gsk_abc", prefs().getString("groq_key", ""))
        assertTrue(SettingsBackup.hasFreeKeys(ctx))
    }

    @Test fun restoreRejectsARandomFile() {
        assertEquals(null, run {
            val f = File(ctx.cacheDir, "junk.bin").apply { writeBytes(byteArrayOf(1, 2, 3, 4, 5)) }
            SettingsBackup.restore(ctx, android.net.Uri.fromFile(f))
        })
    }

    @Test fun keylessPollinationsSendsReferrerAndUiAcceptsKeysFile() {
        assertTrue(File("src/main/java/com/videostudio/app/ai/BackupAi.kt").readText().contains("body.put(\"referrer\", \"videostudio\")"))
        val ui = File("src/main/java/com/videostudio/app/ui/RestoreKeys.kt").readText()
        assertTrue(ui.contains("accepts either your saved backup"))
        assertTrue(File("src/main/java/com/videostudio/app/data/SettingsBackup.kt").readText().contains("KeysFile.import(context, text)"))
    }
}
