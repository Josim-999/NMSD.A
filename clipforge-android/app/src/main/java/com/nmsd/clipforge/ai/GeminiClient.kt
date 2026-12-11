package com.nmsd.clipforge.ai

import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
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
import java.io.IOException

/**
 * Minimal REST client for the Gemini API (free tier at https://aistudio.google.com/apikey).
 * Gemini watches the video itself (frames + audio), so a single call can rank viral moments
 * of a whole YouTube video by URL, or of an uploaded file via the Files API.
 */
class GeminiClient(private val apiKey: String, private val model: String) {
    private val base = "https://generativelanguage.googleapis.com"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    data class GeminiFile(val name: String, val uri: String, val mimeType: String)

    companion object {
        // Free-tier friendly pacing shared across all clients in the process.
        @Volatile private var lastCall = 0L
        private const val MIN_GAP_MS = 6_500L // ~9 requests/min, under the free-tier limit

        fun textPart(text: String) = buildJsonObject { put("text", text) }
        fun fileUriPart(uri: String, mime: String? = null, startSec: Double? = null, endSec: Double? = null) = buildJsonObject {
            putJsonObject("file_data") {
                if (mime != null) put("mime_type", mime)
                put("file_uri", uri)
            }
            if (startSec != null || endSec != null) putJsonObject("video_metadata") {
                if (startSec != null) put("start_offset", "${startSec.toLong()}s")
                if (endSec != null) put("end_offset", "${endSec.toLong()}s")
            }
        }
        fun inlinePart(bytes: ByteArray, mime: String) = buildJsonObject {
            putJsonObject("inline_data") {
                put("mime_type", mime)
                put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
            }
        }
    }

    private suspend fun pace() {
        val wait = lastCall + MIN_GAP_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastCall = System.currentTimeMillis()
    }

    /** Calls generateContent and returns the concatenated text of the first candidate. */
    suspend fun generate(
        parts: List<JsonObject>,
        system: String? = null,
        schema: JsonObject? = null,
        lowMediaResolution: Boolean = false,
        temperature: Double = 0.6,
    ): String {
        val body = buildJsonObject {
            if (system != null) putJsonObject("system_instruction") {
                putJsonArray("parts") { add(textPart(system)) }
            }
            putJsonArray("contents") {
                add(buildJsonObject {
                    put("role", "user")
                    put("parts", JsonArray(parts))
                })
            }
            putJsonObject("generationConfig") {
                put("temperature", temperature)
                if (schema != null) {
                    put("responseMimeType", "application/json")
                    put("responseSchema", schema)
                }
                if (lowMediaResolution) put("mediaResolution", "MEDIA_RESOLUTION_LOW")
            }
        }.toString()

        var attempt = 0
        while (true) {
            attempt++
            pace()
            val req = Request.Builder()
                .url("$base/v1beta/models/$model:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(body.toRequestBody(jsonType))
                .build()
            val resp = try { Http.client.newCall(req).await() } catch (e: IOException) {
                if (attempt < 4) { delay(3000L * attempt); continue } else throw e
            }
            val text = resp.use { it.body?.string() ?: "" }
            if (resp.isSuccessful) {
                val root = Http.json.parseToJsonElement(text).jsonObject
                val cand = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
                    ?: throw ApiException(200, "Gemini returned no result (${root["promptFeedback"] ?: "blocked"})")
                val out = cand["content"]?.jsonObject?.get("parts")?.jsonArray
                    ?.mapNotNull { p ->
                        val o = p.jsonObject
                        if (o["thought"]?.jsonPrimitive?.contentOrNull == "true") null
                        else o["text"]?.jsonPrimitive?.contentOrNull
                    }?.joinToString("") ?: ""
                if (out.isBlank()) throw ApiException(200, "Gemini returned an empty answer (finishReason=${cand["finishReason"]})")
                return out
            }
            val retryable = resp.code == 429 || resp.code >= 500
            if (retryable && attempt < 6) {
                delay(retryDelayMs(text) ?: (5000L * attempt))
                continue
            }
            throw ApiException(resp.code, "Gemini ${resp.code}: ${errorMessage(text)}")
        }
    }

    private fun retryDelayMs(errorBody: String): Long? = runCatching {
        val details = Http.json.parseToJsonElement(errorBody).jsonObject["error"]!!.jsonObject["details"]!!.jsonArray
        details.firstNotNullOfOrNull { it.jsonObject["retryDelay"]?.jsonPrimitive?.contentOrNull }
            ?.removeSuffix("s")?.toDouble()?.let { (it * 1000).toLong() + 500 }
    }.getOrNull()

    private fun errorMessage(body: String): String = runCatching {
        Http.json.parseToJsonElement(body).jsonObject["error"]!!.jsonObject["message"]!!.jsonPrimitive.content
    }.getOrDefault(body.take(300))

    /** Resumable upload to the Gemini Files API (files are kept 48h, free). */
    suspend fun uploadFile(file: File, mime: String, onProgress: (Float) -> Unit): GeminiFile {
        val startReq = Request.Builder()
            .url("$base/upload/v1beta/files")
            .header("x-goog-api-key", apiKey)
            .header("X-Goog-Upload-Protocol", "resumable")
            .header("X-Goog-Upload-Command", "start")
            .header("X-Goog-Upload-Header-Content-Length", file.length().toString())
            .header("X-Goog-Upload-Header-Content-Type", mime)
            .post("""{"file":{"display_name":"${file.name}"}}""".toRequestBody(jsonType))
            .build()
        val uploadUrl = Http.client.newCall(startReq).await().use { r ->
            if (!r.isSuccessful) throw ApiException(r.code, "Gemini upload start failed: ${errorMessage(r.body?.string() ?: "")}")
            r.header("x-goog-upload-url") ?: throw ApiException(r.code, "No upload URL from Gemini")
        }
        val total = file.length()
        val body = object : RequestBody() {
            override fun contentType() = mime.toMediaType()
            override fun contentLength() = total
            override fun writeTo(sink: BufferedSink) {
                file.source().use { src ->
                    var sent = 0L
                    val buf = okio.Buffer()
                    while (true) {
                        val n = src.read(buf, 256 * 1024)
                        if (n == -1L) break
                        sink.write(buf, n)
                        sent += n
                        onProgress(sent.toFloat() / total)
                    }
                }
            }
        }
        val upReq = Request.Builder().url(uploadUrl)
            .header("X-Goog-Upload-Offset", "0")
            .header("X-Goog-Upload-Command", "upload, finalize")
            .post(body).build()
        val text = Http.client.newCall(upReq).await().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(r.code, "Gemini upload failed: ${errorMessage(t)}")
            t
        }
        val f = Http.json.parseToJsonElement(text).jsonObject["file"]!!.jsonObject
        val gf = GeminiFile(f["name"]!!.jsonPrimitive.content, f["uri"]!!.jsonPrimitive.content, mime)
        waitUntilActive(gf.name)
        return gf
    }

    private suspend fun waitUntilActive(name: String) {
        repeat(180) {
            val req = Request.Builder().url("$base/v1beta/$name").header("x-goog-api-key", apiKey).get().build()
            val state = Http.client.newCall(req).await().use { r ->
                val t = r.body?.string() ?: ""
                if (!r.isSuccessful) throw ApiException(r.code, errorMessage(t))
                Http.json.parseToJsonElement(t).jsonObject["state"]?.jsonPrimitive?.contentOrNull
            }
            when (state) {
                "ACTIVE" -> return
                "FAILED" -> throw ApiException(500, "Gemini could not process the video file")
            }
            delay(5000)
        }
        throw ApiException(504, "Timed out waiting for Gemini to process the video")
    }

    /** Lists models usable with generateContent, so users can pick newer free models. */
    suspend fun listModels(): List<String> {
        val req = Request.Builder().url("$base/v1beta/models?pageSize=200").header("x-goog-api-key", apiKey).get().build()
        val text = Http.client.newCall(req).await().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(r.code, errorMessage(t))
            t
        }
        return Http.json.parseToJsonElement(text).jsonObject["models"]?.jsonArray?.mapNotNull { m ->
            val o = m.jsonObject
            val methods = o["supportedGenerationMethods"]?.jsonArray?.map { it.jsonPrimitive.content } ?: emptyList()
            if ("generateContent" in methods) o["name"]?.jsonPrimitive?.content?.removePrefix("models/") else null
        }?.filter { it.startsWith("gemini") && !it.contains("tts") && !it.contains("image") && !it.contains("embedding") }
            ?.sorted() ?: emptyList()
    }
}

/** Tiny DSL for Gemini response schemas (OpenAPI subset). */
object Schema {
    fun obj(required: List<String>, vararg props: Pair<String, JsonElement>) = buildJsonObject {
        put("type", "OBJECT")
        putJsonObject("properties") { props.forEach { (k, v) -> put(k, v) } }
        putJsonArray("required") { required.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
    }
    fun arr(items: JsonElement) = buildJsonObject { put("type", "ARRAY"); put("items", items) }
    fun str(desc: String? = null) = buildJsonObject { put("type", "STRING"); if (desc != null) put("description", desc) }
    fun num(desc: String? = null) = buildJsonObject { put("type", "NUMBER"); if (desc != null) put("description", desc) }
    fun int(desc: String? = null) = buildJsonObject { put("type", "INTEGER"); if (desc != null) put("description", desc) }
    fun bool() = buildJsonObject { put("type", "BOOLEAN") }
    @Suppress("unused") fun list(vararg items: JsonObject) = buildJsonArray { items.forEach { add(it) } }
}
