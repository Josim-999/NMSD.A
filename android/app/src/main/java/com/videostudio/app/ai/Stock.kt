package com.videostudio.app.ai

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

object Stock {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    /** Downloads the best portrait photo for [query] into [out]. Returns the credit line, or null. */
    /**
     * 3.31 fix (owner: "only 1 or 2 pictures"): Pexels always gave its first result, so every picture slot of a scene
     * downloaded the SAME photo (a 4-picture slideshow showed one picture four times). Now it takes the first photo
     * [claim] accepts (the finder's never-repeat set), from 30 results; the search answer is cached by the caller.
     */
    fun pexelsPhoto(key: String, query: String, out: File, claim: (String) -> Boolean = { true }, cache: MutableMap<String, String>? = null): String? {
        if (key.isBlank() || query.isBlank()) return null
        val url = "https://api.pexels.com/v1/search".toHttpUrl().newBuilder()
            .addQueryParameter("query", query.take(80))
            .addQueryParameter("orientation", "portrait")
            .addQueryParameter("per_page", "30")
            .build()
        val body = cache?.get(url.toString()) ?: http.newCall(Request.Builder().url(url).header("Authorization", key).build()).execute().use {
            if (!it.isSuccessful) return null
            it.body?.string() ?: return null
        }.also { cache?.put(url.toString(), it) }
        val json = runCatching { JSONObject(body) }.getOrNull() ?: return null
        val arr = json.optJSONArray("photos") ?: return null
        val photo = (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }.firstOrNull { claim("pexels:" + it.optLong("id")) } ?: return null
        val src = photo.optJSONObject("src") ?: return null
        val image = src.optString("portrait").ifBlank { src.optString("large") }.ifBlank { return null }
        http.newCall(Request.Builder().url(image).build()).execute().use { resp ->
            if (!resp.isSuccessful) return null
            out.parentFile?.mkdirs()
            out.outputStream().use { o -> resp.body!!.byteStream().copyTo(o) }
        }
        return "Photo by ${photo.optString("photographer")} on Pexels (${photo.optString("url")})"
    }

    /**
     * Downloads a portrait stock video clip for [query] into [out] (free Pexels video API, same key).
     * Picks the file closest to 1080 px wide without going over 1920. Returns the credit line, or null.
     */
    fun pexelsVideo(key: String, query: String, out: File, minSeconds: Double, orientation: String = "portrait", about: String = query, maxSide: Int = 1920): String? {
        if (key.isBlank() || query.isBlank()) return null
        var json: JSONObject? = null
        for (base in listOf("https://api.pexels.com/videos/search", "https://api.pexels.com/v1/videos/search")) {
            val url = base.toHttpUrl().newBuilder()
                .addQueryParameter("query", query.take(80))
                .addQueryParameter("orientation", orientation)
                .addQueryParameter("size", "medium")
                .addQueryParameter("per_page", "8")
                .build()
            json = http.newCall(Request.Builder().url(url).header("Authorization", key).build()).execute().use {
                if (it.isSuccessful) JSONObject(it.body?.string() ?: "{}") else null
            }
            if (json != null) break
        }
        val videos = json?.optJSONArray("videos") ?: return null
        // Prefer clips long enough for the scene, then the best portrait file of each.
        val candidates = (0 until videos.length()).mapNotNull { videos.optJSONObject(it) }
            .sortedByDescending { if (it.optDouble("duration", 0.0) >= minSeconds) 1 else 0 }
        for (v in candidates) {
            // The clip must be about the scene: its page name ("/video/man-sleeping-in-bed-123/") holds the search words.
            val slug = v.optString("url").substringAfter("/video/", "").replace('-', ' ')
            if (slug.isNotBlank() && com.videostudio.app.ai.MediaFinder.relevance(about, slug) < com.videostudio.app.ai.MediaFinder.minRelevance(about)) continue
            val files = v.optJSONArray("video_files") ?: continue
            // A background needs ~540 px: the smallest file at least that wide downloads and decodes far faster than full HD.
            val best = (0 until files.length()).mapNotNull { files.optJSONObject(it) }
                .filter { it.optString("file_type") == "video/mp4" && (orientation != "portrait" || it.optInt("height") > it.optInt("width")) && minOf(it.optInt("width"), it.optInt("height")) >= 540 && maxOf(it.optInt("width"), it.optInt("height")) <= maxSide }
                .minByOrNull { it.optInt("width") }
                ?: continue
            val link = best.optString("link")
            if (link.isBlank()) continue
            val ok = http.newCall(Request.Builder().url(link).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                out.parentFile?.mkdirs()
                out.outputStream().use { o -> resp.body!!.byteStream().copyTo(o) }
                true
            }
            if (ok && out.length() > 50_000) {
                return "Video by ${v.optJSONObject("user")?.optString("name") ?: "Pexels"} on Pexels (${v.optString("url")})"
            }
        }
        return null
    }
}
