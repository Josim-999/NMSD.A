package com.nmsd.clipforge.social

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

/**
 * Platforms without an open self-serve upload API (TikTok, Instagram, Facebook, X, Snapchat…)
 * get a one-tap hand-off: the clip opens directly in that app's composer and the caption is copied.
 */
data class Platform(val id: String, val name: String, val pkg: String?, val color: Long, val directApi: Boolean = false)

object SocialShare {
    val platforms = listOf(
        Platform("youtube", "YouTube Shorts", "com.google.android.youtube", 0xFFFF0033, directApi = true),
        Platform("tiktok", "TikTok", "com.zhiliaoapp.musically", 0xFF111111),
        Platform("tiktok_lite", "TikTok Lite", "com.zhiliaoapp.musically.go", 0xFF111111),
        Platform("instagram", "Instagram Reels", "com.instagram.android", 0xFFE1306C),
        Platform("facebook", "Facebook Reels", "com.facebook.katana", 0xFF1877F2),
        Platform("x", "X (Twitter)", "com.twitter.android", 0xFF000000),
        Platform("snapchat", "Snapchat", "com.snapchat.android", 0xFFFFFC00),
        Platform("whatsapp", "WhatsApp Status", "com.whatsapp", 0xFF25D366),
        Platform("linkedin", "LinkedIn", "com.linkedin.android", 0xFF0A66C2),
        Platform("moj", "Moj", "in.mohalla.video", 0xFFFFC107),
        Platform("josh", "Josh", "com.eterno.shortvideos", 0xFFE91E63),
    )

    fun isInstalled(context: Context, pkg: String?): Boolean = pkg != null &&
        runCatching { context.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    fun uriFor(context: Context, file: File) = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    fun share(context: Context, file: File, caption: String, pkg: String?) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("caption", caption))
        val uri = uriFor(context, file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "video/mp4"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (pkg != null && isInstalled(context, pkg)) setPackage(pkg)
        }
        val intent = if (send.`package` != null) send else Intent.createChooser(send, "Share clip")
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
