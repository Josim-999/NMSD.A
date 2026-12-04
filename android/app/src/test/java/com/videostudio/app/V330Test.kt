package com.videostudio.app

import com.videostudio.app.ui.AutoPostChoice
import com.videostudio.app.upload.AutoPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 3.30: helpers behind the sign-in-only auto-post setup. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V330Test {
    @Test fun singlePageIsChosenAutomatically() {
        val one = listOf(AutoPost.Page("111", "My Page"))
        assertEquals("111", AutoPostChoice.onlyPage(one, "")?.id)
        assertEquals("111", AutoPostChoice.onlyPage(one, "gone")?.id) // the saved Page no longer exists
        assertNull(AutoPostChoice.onlyPage(one, "111")) // already chosen
        assertNull(AutoPostChoice.onlyPage(listOf(AutoPost.Page("1", "A"), AutoPost.Page("2", "B")), "")) // owner picks
        assertNull(AutoPostChoice.onlyPage(emptyList(), ""))
    }

    @Test fun pastedKeyIsCleaned() {
        assertEquals("abcdef0123456789XYZ", AutoPostChoice.cleanKey("  Apikey \"abcdef0123456789XYZ\" \n"))
        assertEquals("eyJhbGciOiJIUzI1NiJ9.payload.sig", AutoPostChoice.cleanKey("eyJhbGciOiJIUzI1NiJ9.payload.sig"))
        assertNull(AutoPostChoice.cleanKey(null))
        assertNull(AutoPostChoice.cleanKey("short"))
        assertNull(AutoPostChoice.cleanKey("https://app.upload-post.com/settings"))
    }

    @Test fun signInOpensOnlyWhenSomethingIsMissing() {
        assertEquals(true, AutoPostChoice.needsSignIn(setOf("instagram"), listOf("instagram", "facebook")))
        assertEquals(false, AutoPostChoice.needsSignIn(setOf("instagram", "facebook", "tiktok"), emptyList())) // YouTube may use the direct upload
        assertEquals(true, AutoPostChoice.isConnected("tiktok", setOf("TikTok")))
    }

    @Test fun accountNamesAreRead() {
        val fake = java.net.ServerSocket(0)
        kotlin.concurrent.thread(isDaemon = true) {
            fake.accept().use { sock ->
                val r = sock.getInputStream().bufferedReader(); while (r.readLine().orEmpty().isNotEmpty()) { }
                val body = "{\"success\":true,\"profiles\":[{\"username\":\"videostudio\",\"social_accounts\":{\"instagram\":{\"username\":\"ai_educator100\"},\"facebook\":\"My Page\",\"tiktok\":\"\",\"youtube\":true}}]}"
                sock.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${body.toByteArray().size}\r\nConnection: close\r\n\r\n$body".toByteArray())
            }
        }
        val a = AutoPost("k", "http://127.0.0.1:${fake.localPort}").accounts("videostudio")
        assertEquals(mapOf("instagram" to "ai_educator100", "facebook" to "My Page", "youtube" to ""), a)
        fake.close()
    }
}
