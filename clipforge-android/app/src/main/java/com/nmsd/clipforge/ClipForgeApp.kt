package com.nmsd.clipforge

import android.app.Application
import com.nmsd.clipforge.data.ProjectRepository
import com.nmsd.clipforge.data.SecureStore
import com.nmsd.clipforge.media.YouTubeDownloader
import com.nmsd.clipforge.work.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ClipForgeApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        SecureStore.init(this)
        ProjectRepository.init(this)
        Notifications.createChannels(this)
        // Unpack python/yt-dlp in the background so the first YouTube link starts fast.
        appScope.launch { runCatching { YouTubeDownloader.ensureInit(this@ClipForgeApp) } }
    }
}
