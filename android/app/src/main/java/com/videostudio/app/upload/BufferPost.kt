package com.videostudio.app.upload

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

/**
 * 3.31 (owner: "one-click uploads to Facebook, Instagram and TikTok like YouTube, with my Buffer"): posts the video
 * through the owner's own Buffer account, where Instagram, the Facebook Page and TikTok are already connected.
 * Buffer is an approved app on every network, so no developer account is needed: one personal API key (made once at
 * publish.buffer.com -> Settings -> API, kept only on this phone) and every upload is one tap, no app opens.
 *
 * Calls (all checked live against the owner's account in 3.31):
 * - GraphQL https://api.buffer.com: account { organizations }, channels(input: {organizationId}), createPost(input).
 * - Upload service https://uploads.buffer.com/uploads (tus 1.0.0): the video file itself, then the post uses its asset id.
 */
class BufferPost(
    private val apiKey: String,
    private val api: String = API,
    private val uploads: String = UPLOADS,
) {
    data class Channel(val id: String, val name: String, val service: String, val type: String)
    data class Org(val id: String, val name: String)

    class BufferError(message: String) : Exception(message)

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(180, TimeUnit.SECONDS)
        .writeTimeout(180, TimeUnit.SECONDS)
        .build()

    private fun gql(query: String, variables: JSONObject = JSONObject()): JSONObject {
        if (apiKey.isBlank()) throw BufferError("Add your Buffer API key first.")
        val body = JSONObject().put("query", query).put("variables", variables).toString()
            .toRequestBody("application/json; charset=utf-8".toMediaType())
        http.newCall(Request.Builder().url(api).header("Authorization", "Bearer ${apiKey.trim()}").post(body).build()).execute().use { r ->
            val text = r.body?.string().orEmpty()
            if (r.code == 401 || r.code == 403) throw BufferError("Buffer refused the key (${r.code}). Make a new API key at publish.buffer.com → Settings → API and paste it again.")
            if (r.code == 429) throw BufferError("Buffer's hourly limit is reached; try again in a few minutes.")
            val o = runCatching { JSONObject(text) }.getOrNull() ?: throw BufferError("Buffer answered ${r.code}: ${text.take(120)}")
            o.optJSONArray("errors")?.optJSONObject(0)?.let { throw BufferError("Buffer: ${it.optString("message").take(160)}") }
            return o.optJSONObject("data") ?: throw BufferError("Buffer sent no data (${r.code}).")
        }
    }

    fun organizations(): List<Org> {
        val a = gql("query { account { organizations { id name } } }").optJSONObject("account")?.optJSONArray("organizations") ?: JSONArray()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { Org(it.optString("id"), it.optString("name")) }
    }

    fun channels(organizationId: String): List<Channel> {
        val q = "query(\$input: ChannelsInput!) { channels(input: \$input) { id name displayName service type isDisconnected } }"
        val a = gql(q, JSONObject().put("input", JSONObject().put("organizationId", organizationId))).optJSONArray("channels") ?: JSONArray()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { !it.optBoolean("isDisconnected") }
            .map { Channel(it.optString("id"), it.optString("displayName").ifBlank { it.optString("name") }, it.optString("service"), it.optString("type")) }
    }

    /**
     * 3.49: every channel with its connection state (true = Buffer lost the connection: the owner must reconnect it).
     * An empty list means nothing is connected in Buffer at all.
     */
    fun channelStates(organizationId: String): List<Pair<Channel, Boolean>> {
        val q = "query(\$input: ChannelsInput!) { channels(input: \$input) { id name displayName service type isDisconnected } }"
        val a = gql(q, JSONObject().put("input", JSONObject().put("organizationId", organizationId))).optJSONArray("channels") ?: JSONArray()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
            .map { Channel(it.optString("id"), it.optString("displayName").ifBlank { it.optString("name") }, it.optString("service"), it.optString("type")) to it.optBoolean("isDisconnected") }
    }

    /** Uploads the video to Buffer (one request up to 95 MB, else in 48 MB parts) and returns its asset id. */
    fun uploadVideo(video: File, organizationId: String, progress: (Float) -> Unit = {}): String {
        if (!video.exists()) throw BufferError("Render the video first.")
        val length = video.length()
        fun b64(s: String) = android.util.Base64.encodeToString(s.toByteArray(), android.util.Base64.NO_WRAP)
        val meta = "filename ${b64(video.name.ifBlank { "video.mp4" })},organizationId ${b64(organizationId)}"
        fun part(from: Long, size: Long) = object : RequestBody() {
            override fun contentType() = "application/offset+octet-stream".toMediaType()
            override fun contentLength() = size
            override fun writeTo(sink: BufferedSink) {
                RandomAccessFile(video, "r").use { raf ->
                    raf.seek(from)
                    val buf = ByteArray(64 * 1024); var left = size
                    while (left > 0) {
                        val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n < 0) break
                        sink.write(buf, 0, n); left -= n
                        progress(((from + size - left).toFloat() / length).coerceIn(0f, 1f))
                    }
                }
            }
        }
        fun base(url: String) = Request.Builder().url(url).header("Authorization", "Bearer ${apiKey.trim()}").header("Tus-Resumable", "1.0.0")
        fun asset(code: Int, text: String): String {
            if (code == 401 || code == 403) throw BufferError("Buffer refused the upload ($code). The API key needs the assets permission: make a new key with all permissions.")
            if (code == 429) throw BufferError("Too many uploads to Buffer right now; try again in a minute.")
            val o = runCatching { JSONObject(text) }.getOrNull() ?: throw BufferError("Buffer upload failed ($code): ${text.take(120)}")
            if (o.has("error")) throw BufferError("Buffer upload: ${o.optString("error").take(160)}")
            if (o.optString("status") == "failed") throw BufferError("Buffer could not read the video file.")
            return o.optString("id").ifBlank { throw BufferError("Buffer upload gave no asset id ($code).") }
        }
        if (length <= SINGLE_MAX) {
            val req = base(uploads).header("Upload-Length", length.toString()).header("Upload-Metadata", meta).post(part(0, length)).build()
            http.newCall(req).execute().use { r -> return asset(r.code, r.body?.string().orEmpty()) }
        }
        // Large file: create the upload, then send it in parts (tus PATCH).
        val location = http.newCall(base(uploads).header("Upload-Length", length.toString()).header("Upload-Metadata", meta)
            .post(ByteArray(0).toRequestBody(null)).build()).execute().use { r ->
            if (r.code != 201) asset(r.code, r.body?.string().orEmpty())
            r.header("Location") ?: throw BufferError("Buffer upload gave no address.")
        }.let { if (it.startsWith("http")) it else uploads.substringBefore("/uploads") + it }
        var offset = 0L
        while (offset < length) {
            val size = minOf(CHUNK, length - offset)
            val req = base(location).header("Upload-Offset", offset.toString()).patch(part(offset, size)).build()
            http.newCall(req).execute().use { r ->
                val text = r.body?.string().orEmpty()
                if (offset + size >= length) return asset(r.code, text)
                if (r.code != 204) asset(r.code, text)
                offset = r.header("Upload-Offset")?.toLongOrNull() ?: (offset + size)
            }
        }
        throw BufferError("Buffer upload did not finish.")
    }

    /** The post input for one channel: a Reel on Instagram and the Facebook Page, a video on TikTok, a Short on YouTube. */
    fun postInput(channel: Channel, assetId: String, text: String, title: String, aiLabel: Boolean): JSONObject {
        val meta = when (channel.service) {
            "instagram" -> JSONObject().put("instagram", JSONObject().put("type", "reel").put("shouldShareToFeed", true).put("isAiGenerated", aiLabel))
            "facebook" -> JSONObject().put("facebook", JSONObject().put("type", "reel"))
            "tiktok" -> JSONObject().put("tiktok", JSONObject().put("isAiGenerated", aiLabel))
            "youtube" -> JSONObject().put("youtube", JSONObject().put("type", "short").put("title", title.take(100)).put("categoryId", "27").put("isAiGenerated", aiLabel))
            else -> null
        }
        return JSONObject()
            .put("text", text)
            .put("channelId", channel.id)
            // Instagram personal profiles only allow reminders; everything else posts by itself.
            .put("schedulingType", if (channel.service == "instagram" && channel.type == "profile") "notification" else "automatic")
            .put("mode", "shareNow")
            .put("assets", JSONArray().put(JSONObject().put("video", JSONObject().put("id", assetId))))
            .apply { if (meta != null) put("metadata", meta) }
    }

    /** Publishes now on one channel. Returns null when Buffer took it, else the reason. */
    fun post(channel: Channel, assetId: String, text: String, title: String, aiLabel: Boolean, draft: Boolean = false, dueAt: Long? = null): String? = runCatching {
        val q = "mutation(\$input: CreatePostInput!) { createPost(input: \$input) { __typename ... on PostActionSuccess { post { id status } } ... on MutationError { message } } }"
        val r = gql(q, JSONObject().put("input", postInput(channel, assetId, text, title, aiLabel).apply {
            if (draft) { put("saveToDraft", true); put("mode", "addToQueue") }
            // 3.49: Buffer's servers publish it at this exact time (phone on or off).
            else if (dueAt != null) { put("mode", "customScheduled"); put("dueAt", isoTime(dueAt)) }
        })).optJSONObject("createPost")
        if (r?.optString("__typename") == "PostActionSuccess") { lastPostId = r.optJSONObject("post")?.optString("id"); null } else r?.optString("message")?.ifBlank { null } ?: "Buffer did not take the post."
    }.getOrElse { it.message ?: it.toString() }

    /**
     * 3.48: what really happened to a post: ("sent"|"error"|"sending"|"scheduled"…, error message or null); null when
     * Buffer could not be asked. Buffer takes a post first and only later learns whether the network accepted it.
     */
    fun status(postId: String): Pair<String, String?>? = runCatching {
        val r = gql("query(\$input: PostInput!) { post(input: \$input) { id status error { message } } }",
            JSONObject().put("input", JSONObject().put("id", postId))).optJSONObject("post") ?: return null
        r.optString("status").lowercase() to r.optJSONObject("error")?.optString("message")?.ifBlank { null }
    }.getOrNull()

    /** The id of the last post Buffer took (kept with the project's uploads). */
    var lastPostId: String? = null
        private set

    /** Deletes one Buffer post (used to clean up test drafts). Returns null when deleted, else the reason. */
    fun delete(postId: String): String? = runCatching {
        val r = gql("mutation(\$input: DeletePostInput!) { deletePost(input: \$input) { __typename ... on MutationError { message } } }",
            JSONObject().put("input", JSONObject().put("id", postId))).optJSONObject("deletePost")
        if (r?.optString("__typename") == "DeletePostSuccess") null else r?.optString("message")?.ifBlank { null } ?: "Not deleted."
    }.getOrElse { it.message ?: it.toString() }

    companion object {
        const val API = "https://api.buffer.com"
        const val UPLOADS = "https://uploads.buffer.com/uploads"
        const val KEY_PAGE = "https://publish.buffer.com/settings/api"
        const val SINGLE_MAX = 95L * 1024 * 1024
        const val CHUNK = 48L * 1024 * 1024

        /** ISO 8601 with offset and seconds, as Buffer's dueAt requires ("2026-12-11T15:40:00+03:00"). */
        fun isoTime(epochMs: Long): String = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
            .format(java.time.Instant.ofEpochMilli(epochMs).atZone(java.time.ZoneId.systemDefault()))

        /** Our caption key for a Buffer service. */
        fun captionKey(service: String) = when (service) { "instagram", "facebook", "tiktok", "youtube" -> service; else -> "facebook" }
        fun label(c: Channel) = "${when (c.service) { "instagram" -> "Instagram"; "facebook" -> "Facebook"; "tiktok" -> "TikTok"; "youtube" -> "YouTube"; else -> c.service }} (${c.name})"
    }
}
