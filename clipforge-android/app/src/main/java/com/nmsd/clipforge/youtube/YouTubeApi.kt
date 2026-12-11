package com.nmsd.clipforge.youtube

import com.nmsd.clipforge.ai.ApiException
import com.nmsd.clipforge.ai.Http
import com.nmsd.clipforge.ai.await
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import okio.source
import java.io.File

/** YouTube Data API v3: channel info + resumable video upload. */
object YouTubeApi {
    data class Channel(val id: String, val title: String, val thumbnail: String?, val subscribers: String?)

    suspend fun myChannel(): Channel {
        val req = Request.Builder()
            .url("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true")
            .header("Authorization", "Bearer ${YouTubeAuth.token()}").get().build()
        val text = Http.client.newCall(req).await().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(r.code, "YouTube ${r.code}: ${t.take(300)}")
            t
        }
        val item = Http.json.parseToJsonElement(text).jsonObject["items"]?.jsonArray?.firstOrNull()?.jsonObject
            ?: throw ApiException(404, "This Google account has no YouTube channel")
        val sn = item["snippet"]!!.jsonObject
        return Channel(
            item["id"]!!.jsonPrimitive.content,
            sn["title"]?.jsonPrimitive?.contentOrNull ?: "My channel",
            sn["thumbnails"]?.jsonObject?.get("default")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull,
            item["statistics"]?.jsonObject?.get("subscriberCount")?.jsonPrimitive?.contentOrNull,
        )
    }

    /**
     * Uploads a Short. Vertical videos up to 3 minutes are classified as Shorts automatically;
     * "#Shorts" in the title/description helps discovery. Returns the new video id.
     */
    suspend fun upload(
        file: File, title: String, description: String, tags: List<String>,
        privacy: String, publishAtIso: String?, madeForKids: Boolean, language: String?,
        onProgress: (Float) -> Unit,
    ): String {
        val safeTitle = buildTitle(title)
        val meta = buildJsonObject {
            putJsonObject("snippet") {
                put("title", safeTitle)
                put("description", description.take(4900))
                putJsonArray("tags") { tags.take(15).forEach { add(JsonPrimitive(it.take(30))) } }
                put("categoryId", "22")
                if (!language.isNullOrBlank() && language != "auto") { put("defaultLanguage", language); put("defaultAudioLanguage", language) }
            }
            putJsonObject("status") {
                if (publishAtIso != null) { put("privacyStatus", "private"); put("publishAt", publishAtIso) }
                else put("privacyStatus", privacy)
                put("selfDeclaredMadeForKids", madeForKids)
                put("embeddable", true)
            }
        }.toString()

        val token = YouTubeAuth.token()
        val start = Request.Builder()
            .url("https://www.googleapis.com/upload/youtube/v3/videos?uploadType=resumable&part=snippet,status")
            .header("Authorization", "Bearer $token")
            .header("X-Upload-Content-Type", "video/mp4")
            .header("X-Upload-Content-Length", file.length().toString())
            .post(meta.toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .build()
        val location = Http.client.newCall(start).await().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, friendly(r.code, r.body?.string() ?: ""))
            r.header("Location") ?: throw ApiException(500, "YouTube did not return an upload session")
        }

        val total = file.length()
        val body = object : RequestBody() {
            override fun contentType() = "video/mp4".toMediaType()
            override fun contentLength() = total
            override fun writeTo(sink: BufferedSink) {
                file.source().use { src ->
                    val buf = okio.Buffer(); var sent = 0L
                    while (true) {
                        val n = src.read(buf, 256 * 1024); if (n == -1L) break
                        sink.write(buf, n); sent += n; onProgress(sent.toFloat() / total)
                    }
                }
            }
        }
        val put = Request.Builder().url(location).header("Authorization", "Bearer $token").put(body).build()
        val text = Http.client.newCall(put).await().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(r.code, friendly(r.code, t))
            t
        }
        return Http.json.parseToJsonElement(text).jsonObject["id"]!!.jsonPrimitive.content
    }

    fun buildTitle(title: String): String {
        val t = title.trim().ifBlank { "New Short" }
        return if (t.contains("#shorts", ignoreCase = true) || t.length + 8 > 100) t.take(100) else "$t #Shorts"
    }

    private fun friendly(code: Int, body: String): String = when {
        body.contains("quotaExceeded") -> "YouTube daily upload quota reached (10,000 units ≈ 6 uploads/day on a new Google Cloud project). Try again tomorrow or request more quota."
        body.contains("uploadLimitExceeded") -> "Your channel hit YouTube's upload limit for today."
        body.contains("youtubeSignupRequired") -> "This Google account has no YouTube channel yet."
        code == 401 -> "YouTube session expired – reconnect your channel in Accounts."
        code == 403 && body.contains("accessNotConfigured") -> "Enable 'YouTube Data API v3' in your Google Cloud project."
        else -> "YouTube $code: ${body.take(300)}"
    }
}
