package com.videostudio.app

import androidx.test.core.app.ApplicationProvider
import com.videostudio.app.data.Settings
import com.videostudio.app.upload.Share
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

/** 3.28: no-key posting to the Facebook PAGE, and auto-post through Upload-Post (one key, one-click sign-in). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V328Test {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    // 3.33 (owner): zero API keys; the Upload-Post auto-post test went with the feature.

    @Test fun noKeyPostingGoesToThePage() {
        val s = Settings(ctx).apply { fbPageName = "My Page"; igViaPage = false }
        assertEquals(listOf("tiktok", "instagram", "facebook_page"), Share.mainFor(setOf("tiktok", "instagram", "facebook", "facebook_page"), s))
        s.igViaPage = true
        assertEquals("Instagram is posted from the Page in Business Suite", listOf("tiktok", "facebook_page"), Share.mainFor(setOf("tiktok", "instagram", "facebook_page"), s))
        assertTrue(Share.hintFor("facebook_page", s).startsWith("Page: My Page."))
        assertEquals("without Business Suite: the Facebook app", listOf("tiktok", "facebook"), Share.mainFor(setOf("tiktok", "facebook"), s))
    }
}
