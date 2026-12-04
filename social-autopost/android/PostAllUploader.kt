package com.yourapp.upload

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * One-click "Post to all" button: sends the video once to your own n8n server,
 * which then uploads it to YouTube, Facebook Page, Instagram Reels and TikTok.
 *
 * Gradle: implementation("com.squareup.okhttp3:okhttp:4.12.0")
 * Manifest: <uses-permission android:name="android.permission.INTERNET" />
 */
enum class Platform(val key: String) { YOUTUBE("youtube"), FACEBOOK("facebook"), INSTAGRAM("instagram"), TIKTOK("tiktok") }

class PostAllUploader(
    private val webhookUrl: String,   // e.g. https://n8n.yourdomain.com/webhook/post-all
    private val appSecret: String     // same value as CONFIG.appSecret in the n8n "Prepare" node
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.MINUTES)   // big videos on slow mobile data
        .readTimeout(2, TimeUnit.MINUTES)
        .build()

    /** Returns true when n8n accepted the video. n8n then posts it in the background. */
    suspend fun postToAll(
        video: File,
        title: String,
        caption: String,
        platforms: Set<Platform> = Platform.values().toSet()
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("title", title)
                .addFormDataPart("caption", caption)
                .addFormDataPart("targets", platforms.joinToString(",") { it.key })
                .addFormDataPart("video", video.name, video.asRequestBody("video/mp4".toMediaType()))
                .build()
            val request = Request.Builder()
                .url(webhookUrl)
                .header("X-App-Secret", appSecret)
                .post(body)
                .build()
            client.newCall(request).execute().use { resp ->
                check(resp.isSuccessful) { "Server said ${resp.code}: ${resp.body?.string()}" }
                resp.body?.string().orEmpty()
            }
        }
    }
}

/* Jetpack Compose button example:

val scope = rememberCoroutineScope()
val uploader = remember { PostAllUploader("https://n8n.yourdomain.com/webhook/post-all", BuildConfig.POST_ALL_SECRET) }
Button(onClick = {
    scope.launch {
        uploader.postToAll(videoFile, title = "My video", caption = "Caption #hashtags")
            .onSuccess { Toast.makeText(ctx, "Posting to all platforms…", Toast.LENGTH_SHORT).show() }
            .onFailure { Toast.makeText(ctx, "Failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }
}) { Text("Post to all") }
*/
