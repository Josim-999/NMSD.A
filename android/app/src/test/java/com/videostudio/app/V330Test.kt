package com.videostudio.app

import com.videostudio.app.ui.AutoPostChoice
import com.videostudio.app.upload.AutoPost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** 3.30: helpers behind the sign-in-only auto-post setup. */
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
}
