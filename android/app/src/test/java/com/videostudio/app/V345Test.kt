package com.videostudio.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.ai.BackupAi
import com.videostudio.app.data.BundledKeys
import com.videostudio.app.data.Upload
import com.videostudio.app.ui.bufferStatusRows
import com.videostudio.app.upload.BufferPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

/** 3.45: built-in keys, seven no-key writers, Buffer upload status per platform, restore card off the front page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V345Test {
    private fun scramble(text: String): ByteArray {
        val pad = MessageDigest.getInstance("SHA-256").digest("videostudio-bundled-keys-v1".toByteArray())
        val raw = text.toByteArray()
        return ByteArray(raw.size) { (raw[it].toInt() xor pad[it % pad.size].toInt() xor (it * 31 and 0xff)).toByte() }
    }

    @Test fun bundledKeysRoundTripAndOnlyKnownNames() {
        val text = "# my keys\ngemini_key = AIzaFAKE123 # paid\ngroq_key=gsk_fake\nnot_a_key = x\nopenrouter_key =\n"
        assertEquals(text, BundledKeys.unscramble(scramble(text)))
        val m = BundledKeys.parse(text)
        assertEquals(mapOf("gemini_key" to "AIzaFAKE123", "groq_key" to "gsk_fake"), m)
    }

    @Test fun bundledKeysNeverReplaceATypedKey() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        // The test APK carries no keys file, so apply() changes nothing and never fails.
        assertEquals(0, BundledKeys.apply(ctx))
        val src = File("src/main/java/com/videostudio/app/data/BundledKeys.kt").readText()
        assertTrue(src.contains("if (prefs.getString(name, \"\").isNullOrBlank())"))
        assertTrue(File("build.gradle.kts").readText().contains("bundled-keys.txt") && File("../.gitignore").readText().contains("bundled-keys.txt"))
    }

    @Test fun sevenWritersNeedNoKeyAtAll() {
        val none = BackupAi.Keys(keyless = true)
        val usable = BackupAi.all(none).filter { it.usable }.map { it.id }.toSet()
        for (id in listOf("ovh", "pollinations", "openrouter", "kilo", "aihorde", "llm7", "opencode")) assertTrue("$id keyless", id in usable)
        assertTrue(BackupAi.all(none).first { it.id == "llm7" }.preferred.contains("gpt-oss:20b"))
        assertTrue(BackupAi.all(none).first { it.id == "opencode" }.preferred.all { it.endsWith("-free") })
        val off = BackupAi.all(BackupAi.Keys(keyless = false)).filter { it.usable }.map { it.id }
        assertTrue("llm7/opencode need a key when keyless is off", "llm7" !in off && "opencode" !in off)
    }

    @Test fun bufferShowsEachPlatformUploadedOrNot() {
        val ig = BufferPost.Channel("1", "mypage", "instagram", "business")
        val tt = BufferPost.Channel("2", "me", "tiktok", "business")
        val fb = BufferPost.Channel("3", "page", "facebook", "page")
        val last = "${BufferPost.label(ig)}: posted · ${BufferPost.label(tt)}: video too long"
        val rows = bufferStatusRows(listOf(ig, tt, fb), last, listOf(Upload("instagram", "buffer:9", "public", 1L)), running = false)
        assertEquals(listOf(true, false, null), rows.map { it.second })
        assertTrue(rows[1].third.contains("video too long"))
        assertTrue(bufferStatusRows(listOf(ig), "", emptyList(), false).isEmpty())
    }
}
