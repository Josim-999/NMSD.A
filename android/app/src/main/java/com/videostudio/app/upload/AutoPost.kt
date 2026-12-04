package com.videostudio.app.upload

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 3.28: direct upload to Instagram, a Facebook PAGE and TikTok without a Meta or TikTok developer account, the way
 * posting services work: Upload-Post (upload-post.com) is the approved app; the owner makes a free account there, pastes
 * ONE key, then signs in to each network with one click on Upload-Post's connect page (opened from the app), picks the
 * Facebook Page, and the app uploads the finished video file itself. Plain HTTPS with OkHttp.
 */
class AutoPost(private val apiKey: String, private val base: String = BASE) {
    class AutoPostError(msg: String) : Exception(msg)
    data class Page(val id: String, val name: String)

    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(5, TimeUnit.MINUTES)
        .writeTimeout(10, TimeUnit.MINUTES).callTimeout(15, TimeUnit.MINUTES).build()

    private fun req(path: String) = Request.Builder().url(base + path).header("Authorization", "Apikey $apiKey").header("Accept", "application/json")

    private fun call(r: Request): JSONObject {
        if (apiKey.isBlank()) throw AutoPostError("Add your Upload-Post key in Settings → Auto-post first.")
        val (code, text) = http.newCall(r).execute().use { it.code to (it.body?.string() ?: "") }
        val o = runCatching { JSONObject(text) }.getOrElse { JSONObject().put("raw", text.take(300)) }
        if (code !in 200..299 || o.optBoolean("success", true) == false) {
            val msg = o.optString("message").ifBlank { o.optString("error").ifBlank { o.optString("raw") } }.take(220)
            throw AutoPostError("Upload-Post answered $code${if (msg.isNotBlank()) ": $msg" else ""}")
        }
        return o
    }

    /** Makes the app's profile on Upload-Post (once); an existing one is fine. */
    fun ensureProfile(profile: String) {
        runCatching { call(req("/api/uploadposts/users").post(JSONObject().put("username", profile).toString().toRequestBody(JSON)).build()) }
            .onFailure { if (!(it.message ?: "").contains("exist", true) && !(it.message ?: "").contains("409")) throw it }
    }

    /** The one-click connect page: the owner signs in to Instagram, Facebook and TikTok there (no developer account). */
    fun connectUrl(profile: String): String {
        ensureProfile(profile)
        val o = call(req("/api/uploadposts/users/generate-jwt").post(JSONObject().put("username", profile).toString().toRequestBody(JSON)).build())
        return o.optString("access_url").ifBlank { o.optString("url") }.ifBlank { throw AutoPostError("Upload-Post did not return a connect link.") }
    }

    /** Which networks are connected on the profile (for the "Connected ✓" marks). */
    fun connected(profile: String): Set<String> {
        val o = call(req("/api/uploadposts/users").get().build())
        val users = o.optJSONArray("profiles") ?: o.optJSONArray("users") ?: JSONArray()
        for (i in 0 until users.length()) {
            val u = users.optJSONObject(i) ?: continue
            if (u.optString("username") != profile) continue
            val social = u.optJSONObject("social_accounts") ?: return emptySet()
            return social.keys().asSequence().filter { k -> social.opt(k).let { it != null && it != JSONObject.NULL && it.toString().isNotBlank() && it.toString() != "false" } }.toSet()
        }
        return emptySet()
    }

    /** The Facebook Pages the owner can post to (picked once in Settings). */
    fun facebookPages(profile: String): List<Page> {
        val o = call(req("/api/uploadposts/facebook/pages?profile=" + java.net.URLEncoder.encode(profile, "UTF-8")).get().build())
        val arr = o.optJSONArray("pages") ?: o.optJSONArray("data") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.map { Page(it.optString("page_id").ifBlank { it.optString("id") }, it.optString("name").ifBlank { it.optString("page_name") }) }
            .filter { it.id.isNotBlank() }
    }

    /** Uploads the video to every chosen network at once; returns a short result per network. */
    fun upload(video: File, profile: String, platforms: List<String>, title: String, captions: Map<String, String>, facebookPageId: String): String {
        if (!video.exists()) throw AutoPostError("Make the video first.")
        if ("facebook" in platforms && facebookPageId.isBlank()) throw AutoPostError("Choose your Facebook Page in Settings → Auto-post first.")
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("user", profile)
            .addFormDataPart("title", title.take(2200))
            .addFormDataPart("video", video.name, video.asRequestBody("video/mp4".toMediaType()))
        for (p in platforms) body.addFormDataPart("platform[]", p)
        captions["tiktok"]?.let { body.addFormDataPart("tiktok_title", it.take(2200)) }
        captions["instagram"]?.let { body.addFormDataPart("instagram_title", it.take(2200)); body.addFormDataPart("media_type", "REELS") }
        captions["facebook"]?.let { body.addFormDataPart("facebook_title", it.take(5000)) }
        captions["youtube"]?.let { body.addFormDataPart("youtube_title", it.take(100)) }
        if (facebookPageId.isNotBlank()) body.addFormDataPart("facebook_page_id", facebookPageId)
        val o = call(req("/api/upload").post(body.build()).build())
        val results = o.optJSONObject("results")
        return platforms.joinToString(" · ") { p ->
            val r = results?.optJSONObject(p)
            val ok = r?.optBoolean("success", true) ?: true
            "${name(p)}: " + if (ok) "posted" else (r?.optString("error")?.take(80) ?: "failed")
        }
    }

    companion object {
        const val BASE = "https://api.upload-post.com"
        const val SIGNUP = "https://app.upload-post.com"
        private val JSON = "application/json".toMediaType()
        /** The networks auto-post supports here, in the owner's order. */
        val PLATFORMS = listOf("youtube", "instagram", "facebook", "tiktok")
        fun name(p: String) = when (p) { "facebook" -> "Facebook Page"; "instagram" -> "Instagram"; "tiktok" -> "TikTok"; "youtube" -> "YouTube"; else -> p }
    }
}
