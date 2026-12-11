package com.nmsd.clipforge.media

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** yt-dlp (via youtubedl-android) – the same downloader the Python clip generators use. */
object YouTubeDownloader {
    data class Info(val id: String, val title: String, val durationSec: Double, val thumbnail: String?)

    private val initLock = Mutex()
    @Volatile private var ready = false

    suspend fun ensureInit(context: Context) = initLock.withLock {
        if (ready) return@withLock
        withContext(Dispatchers.IO) {
            YoutubeDL.getInstance().init(context.applicationContext)
            FFmpeg.getInstance().init(context.applicationContext)
        }
        ready = true
    }

    fun isYouTubeUrl(url: String): Boolean =
        Regex("""^(https?://)?((www|m|music)\.)?(youtube\.com|youtu\.be)/.+""", RegexOption.IGNORE_CASE).matches(url.trim())

    /** Normalises shorts/live/mobile links into a canonical watch URL that Gemini accepts. */
    fun canonicalUrl(url: String): String {
        val u = url.trim()
        val id = Regex("""(?:v=|youtu\.be/|shorts/|live/|embed/)([A-Za-z0-9_-]{11})""").find(u)?.groupValues?.get(1)
        return if (id != null) "https://www.youtube.com/watch?v=$id" else u
    }

    suspend fun info(context: Context, url: String): Info {
        ensureInit(context)
        return withContext(Dispatchers.IO) {
            val v = YoutubeDL.getInstance().getInfo(YoutubeDLRequest(url).apply { addOption("--no-playlist") })
            Info(v.id ?: "", v.title ?: "YouTube video", v.duration.toDouble(), v.thumbnail)
        }
    }

    suspend fun download(context: Context, url: String, outDir: File, processId: String, onProgress: (Float, String) -> Unit): File {
        ensureInit(context)
        return withContext(Dispatchers.IO) {
            outDir.mkdirs()
            val req = YoutubeDLRequest(url).apply {
                // Prefer H.264 + AAC (hardware decodable everywhere), cap at 1080p.
                addOption("-f", "bv*[height<=1080][vcodec^=avc1]+ba[ext=m4a]/b[height<=1080][ext=mp4]/bv*[height<=1080]+ba/b[height<=1080]/b")
                addOption("--merge-output-format", "mp4")
                addOption("--no-playlist")
                addOption("--no-part")
                addOption("-o", File(outDir, "source.%(ext)s").absolutePath)
            }
            YoutubeDL.getInstance().execute(req, processId) { p, _, line ->
                onProgress((p / 100f).coerceIn(0f, 1f), line)
            }
            outDir.listFiles()?.filter { it.name.startsWith("source.") && it.length() > 0 }
                ?.maxByOrNull { it.length() } ?: error("Download finished but no video file was produced")
        }
    }

    fun cancel(processId: String) { runCatching { YoutubeDL.getInstance().destroyProcessById(processId) } }

    suspend fun updateEngine(context: Context): String {
        ensureInit(context)
        return withContext(Dispatchers.IO) {
            YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)?.name ?: "DONE"
        }
    }
}
