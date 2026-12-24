package com.videostudio.app.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

open class GeminiError(message: String) : Exception(message)

/** Every model we tried has used up its quota (usually the free daily limit). */
class GeminiQuotaError(message: String, val perMinute: Boolean = false) : GeminiError(message)

data class GeminiReply(val text: String, val sources: List<Pair<String, String>>, val model: String = "")

/**
 * Gemini client that keeps working when a model's free quota runs out (HTTP 429):
 * - a per-minute limit: waits the time Gemini asks for, then tries again;
 * - a daily limit (or a model with no free quota): moves to the next model in the list and
 *   remembers until the daily reset (midnight Pacific time) not to try that model again;
 * - an unknown or retired model name: moves on as well.
 * The fallback models cost the same or less than the usual ones.
 */
class Gemini(
    private val apiKey: String,
    private val base: String = "https://generativelanguage.googleapis.com/v1beta/models/%s:generateContent",
    /** Told when the client changes model, so the job log can say so. */
    private val notice: (String) -> Unit = {},
    /** Longest wait for a per-minute limit before moving on, in milliseconds. */
    private val maxWaitMs: Long = 65_000,
    /** Try every model the key can use (Gemini Flash, then Gemma) when the usual ones run out. */
    private val autoSwitch: Boolean = true,
    private val listUrl: String = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000",
    /** Only the given model and fallbacks (premium: never drop to a cheaper model on its own). */
    private val strict: Boolean = false,
    /** Longest single answer in seconds (3.19: the script studio uses 60 s; a stuck call moves to the next model). */
    private val callTimeoutSec: Long = 100,
    /** 3.26: a name for this key ("free1"...). Its used-up models are tracked apart from the paid key's. */
    private val scope: String = "",
) {
    private fun mark(m: String) = if (scope.isEmpty()) m else "$scope|$m"
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .callTimeout(callTimeoutSec, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private class ModelMissing(msg: String) : Exception(msg)
    /** [daily] false = only a per-minute limit: the model is rested for a few minutes, not the whole day. */
    private class OutOfQuota(msg: String, val daily: Boolean = true) : Exception(msg)

    /** Tries [model], then [fallbacks], then the built-in list, skipping models known to be out of quota today. */
    fun generate(
        prompt: String,
        model: String,
        json: Boolean = false,
        search: Boolean = false,
        fallbacks: List<String> = emptyList(),
        /** 3.37: the paid key's last try asks once even when every model was marked used up earlier (marks can be stale). */
        retryMarked: Boolean = false,
        /** A JPEG to look at (picture checks). */
        image: ByteArray? = null,
        /** Lower for research and fact-checking (precise), higher for the writer (lively). */
        temperature: Double = 0.8,
        /** How hard the model thinks first: "low" (fast; research, checks), "medium" (writing) or null (model default, slowest). */
        thinking: String? = null,
    ): GeminiReply {
        if (apiKey.isBlank()) throw GeminiError("Add your Gemini API key in Settings (free at aistudio.google.com/apikey).")
        val extra = if (strict) emptyList() else if (autoSwitch) available() else FALLBACK_MODELS
        val chain = (listOf(model) + fallbacks + extra).map { it.trim().removePrefix("models/") }
            .filter { it.isNotEmpty() }.distinct()
            // Google Search grounding only works on Gemini models, not on Gemma.
            .filter { !search || supportsSearch(it) }
            .take(MAX_TRIES)
        val tried = ArrayList<String>()
        var lastProblem = ""
        var anyDaily = false  // 3.40: tell "used up for today" apart from "busy for a minute" (a per-minute limit).
        for (m in chain) {
            if (exhaustedToday(mark(m))) continue
            if (tried.isNotEmpty()) notice("Switching to $m (${lastProblem}).")
            tried.add(m)
            try {
                return call(prompt, m, json, search, image, temperature, thinking).copy(model = m)
            } catch (e: OutOfQuota) {
                if (e.daily) { markExhausted(mark(m)); anyDaily = true } else markResting(mark(m))
                lastProblem = if (e.daily) "$m: ${if (keyOnFreeTier == true) "free-tier daily quota used up" else "daily limit reached"}" else "$m: busy for a minute"
            } catch (e: ModelMissing) {
                lastProblem = "$m is not available"
            }
        }
        if (tried.isEmpty() && retryMarked && chain.isNotEmpty()) {
            val m = chain.first()
            notice("Asking $m once more (it was marked as used up earlier).")
            tried.add(m)
            try {
                return call(prompt, m, json, search, image, temperature, thinking).copy(model = m)
            } catch (e: OutOfQuota) {
                if (e.daily) markExhausted(mark(m)) else markResting(mark(m))
            } catch (e: ModelMissing) { }
        }
        // 3.40: if nothing was actually used up for the day, the models are only busy this minute — not a dead end.
        if (!anyDaily && tried.isNotEmpty()) throw GeminiQuotaError(
            "The free AI is busy right now (per-minute limit on all ${tried.size} model(s)); it just needs a short wait.",
            perMinute = true,
        )
        throw GeminiQuotaError(
            "Every free AI model on your key is used up for today (${tried.size} tried: ${tried.ifEmpty { chain }.joinToString()}). " +
                "Free quotas reset at midnight Pacific time."
        )
    }

    private fun call(prompt: String, model: String, json: Boolean, search: Boolean, image: ByteArray? = null, temperature: Double = 0.8, thinking: String? = null): GeminiReply {
        val parts = JSONArray().put(JSONObject().put("text", prompt))
        if (image != null) parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg")
            .put("data", android.util.Base64.encodeToString(image, android.util.Base64.NO_WRAP))))
        val body = JSONObject().put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
        val config = JSONObject().put("temperature", temperature)
        // Gemma on the Gemini API has no JSON mode; the prompt already asks for JSON and extractJson reads it.
        if (json && !isGemma(model)) config.put("responseMimeType", "application/json")
        thinkingConfig(model, thinking)?.let { config.put("thinkingConfig", it) }
        body.put("generationConfig", config)
        if (search) body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))

        var lastError = ""
        var networkTries = 0
        var rateTries = 0
        while (true) {
            val (code, text) = try {
                http.newCall(
                    Request.Builder()
                        .url(base.format(model))
                        .header("x-goog-api-key", apiKey)
                        .post(body.toString().toRequestBody("application/json".toMediaType()))
                        .build()
                ).execute().use { it.code to (it.body?.string() ?: "") }
            } catch (e: Exception) {
                lastError = "network: ${e.message}"
                // A call that ran out of time: the next model answers instead of waiting the same time again.
                if (e is java.io.InterruptedIOException && callTimeoutSec < 100) throw ModelMissing("$model took longer than $callTimeoutSec s")
                if (++networkTries > 3) throw GeminiError("Could not reach Gemini ($lastError). Check the internet connection.")
                Thread.sleep(longArrayOf(2000, 6000, 15000)[networkTries - 1])
                continue
            }
            when {
                code == 200 -> {
                    val reply = parse(text) ?: run {
                        lastError = "Gemini returned an empty answer"
                        if (++networkTries > 2) throw GeminiError(lastError)
                        null
                    }
                    if (reply != null) return reply
                }
                code == 404 -> throw ModelMissing("Gemini does not know the model \"$model\"")
                code == 429 -> {
                    val q = quotaInfo(text)
                    // A per-minute limit clears by itself: wait as long as Gemini says, a couple of times.
                    if (!q.daily && q.retryMs in 1..maxWaitMs && rateTries < 2) {
                        rateTries++
                        notice("Gemini asked to slow down; waiting ${q.retryMs / 1000} s.")
                        Thread.sleep(q.retryMs)
                        continue
                    }
                    if (scope.isEmpty()) keyOnFreeTier = q.freeTier
                    lastQuota = "$model: " + quotaDetail(text)
                    throw OutOfQuota(reason(text), daily = q.daily)
                }
                code == 400 && (text.contains("not supported", true) || text.contains("not enabled", true) ||
                    text.contains("not found", true)) -> throw ModelMissing(reason(text))
                // A model that does not take this thinking setting: ask again with its default once.
                code == 400 && config.has("thinkingConfig") && text.contains("think", true) -> { config.remove("thinkingConfig"); continue }
                code == 400 || code == 401 || code == 403 -> throw GeminiError(explain(code, text))
                else -> {
                    // 500/503: Gemini is busy. Short waits, then the next model.
                    lastError = "Gemini answered $code: ${reason(text)}"
                    if (++networkTries > 3) throw ModelMissing(lastError)
                    Thread.sleep(longArrayOf(3000, 8000, 20000)[networkTries - 1])
                }
            }
        }
    }

    private fun parse(text: String): GeminiReply? {
        val o = JSONObject(text)
        val cand = o.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw GeminiError("Gemini returned no answer: " + (o.optJSONObject("promptFeedback")?.toString() ?: text.take(300)))
        val parts = cand.optJSONObject("content")?.optJSONArray("parts")
        val sb = StringBuilder()
        if (parts != null) for (i in 0 until parts.length()) {
            val part = parts.getJSONObject(i)
            if (!part.optBoolean("thought")) sb.append(part.optString("text"))
        }
        val sources = ArrayList<Pair<String, String>>()
        cand.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")?.let { chunks ->
            for (i in 0 until chunks.length()) {
                chunks.optJSONObject(i)?.optJSONObject("web")?.let { sources.add(it.optString("title") to it.optString("uri")) }
            }
        }
        return if (sb.isNotBlank()) GeminiReply(sb.toString(), sources) else null
    }

    /** Every text model this key can call, best first; cached for six hours. Falls back to a built-in list. */
    fun available(): List<String> {
        cachedModels?.let { (at, list) -> if (System.currentTimeMillis() - at < 6 * 3600_000L) return list }
        val names = runCatching {
            http.newCall(Request.Builder().url(listUrl).header("x-goog-api-key", apiKey).get().build()).execute().use { r ->
                if (!r.isSuccessful) return@use null
                val arr = JSONObject(r.body?.string() ?: "").optJSONArray("models") ?: return@use null
                (0 until arr.length()).mapNotNull { i ->
                    val o = arr.optJSONObject(i) ?: return@mapNotNull null
                    val methods = o.optJSONArray("supportedGenerationMethods")
                    val ok = methods != null && (0 until methods.length()).any { methods.optString(it) == "generateContent" }
                    if (ok) o.optString("name").removePrefix("models/") else null
                }
            }
        }.getOrNull()
        val ranked = if (names.isNullOrEmpty()) FALLBACK_MODELS + GEMMA_FALLBACKS else rank(names)
        if (!names.isNullOrEmpty()) cachedModels = System.currentTimeMillis() to ranked
        return ranked
    }

    /** Result of [test]: whether the premium model answered, and what Google said if it did not. */
    data class KeyTest(val ok: Boolean, val model: String, val message: String)

    /**
     * Settings → "Test my Gemini key": one tiny request to the best Pro model on the key. Shows the model,
     * and on failure Google's exact reason, whether it is a free-tier quota and the key's project number,
     * so it can be matched with the billed project in AI Studio.
     */
    fun test(testPreferred: List<String> = emptyList()): KeyTest {
        forgetQuotas()
        val chain = premiumChain(runCatching { available() }.getOrDefault(emptyList()), testPreferred)
        val model = chain.first()
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "Reply with the single word OK.")))))
        return try {
            val (code, text) = http.newCall(Request.Builder().url(base.format(model)).header("x-goog-api-key", apiKey)
                .post(body.toString().toRequestBody("application/json".toMediaType())).build()).execute().use { it.code to (it.body?.string() ?: "") }
            when (code) {
                200 -> { keyOnFreeTier = keyOnFreeTier.takeIf { it == false }; KeyTest(true, model, "Gemini premium works: $model answered. Scripts use it first (then ${chain.drop(1).take(2).joinToString()}).") }
                429 -> {
                    val q = quotaInfo(text); keyOnFreeTier = q.freeTier
                    KeyTest(false, model, (if (q.freeTier) BILLING_HELP + " " else "$model is at its limit right now. ") + "Google says: " + quotaDetail(text))
                }
                else -> KeyTest(false, model, "$model: " + explain(code, text))
            }
        } catch (e: Exception) {
            KeyTest(false, model, "Could not reach Gemini (${e.message}). Check the internet connection.")
        }
    }

    private fun reason(text: String): String =
        runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrElse { text.take(300) }

    private fun explain(code: Int, text: String): String {
        val r = reason(text)
        return when {
            r.contains("API key not valid", true) || r.contains("API_KEY_INVALID", true) ->
                "Gemini did not accept the API key. Copy it again from aistudio.google.com/apikey into Settings."
            code == 403 && r.contains("location", true) -> "Gemini is not available in your region with this key ($r)."
            else -> "Gemini refused the request ($code): $r"
        }
    }

    companion object {
        /**
         * Tried after the chosen model, cheapest-first among the widely available ones. Unknown names
         * are skipped automatically, so this list can stay as it is when Google renames models.
         */
        val FALLBACK_MODELS = listOf("gemini-flash-latest", "gemini-flash-lite-latest", "gemini-3.8-flash", "gemini-3.1-flash-lite")

        /**
         * 3.54 (owner's order, Google AI Studio "migrate to Gemini Hydrogen"): the main model for research and scripts.
         * gemini-3.8-flash (the 3.12 model) stays right behind it, so a key without Hydrogen loses no time. Gemini 2.x
         * models are retired by Google and left out of every list.
         */
        const val MAIN_MODEL = "gemini-4-hydrogen"
        const val PREVIOUS_MAIN = "gemini-3.8-flash"

        /** Named fast general-purpose families (no "flash" in the name) that rank with Flash, never with the slow Pro group. */
        private val FAST_FAMILIES = listOf("hydrogen", "helium")
        fun isFast(name: String) = name.contains("flash") || FAST_FAMILIES.any { name.contains(it) }

        /** Gemma models on the same key have their own, much larger free daily quota: the last safety net. */
        val GEMMA_FALLBACKS = listOf("gemma-4-31b-it", "gemma-4-26b-a4b-it", "gemma-3-27b-it", "gemma-3-12b-it")

        const val MAX_TRIES = 16

        @Volatile private var cachedModels: Pair<Long, List<String>>? = null

        /**
         * Premium order for the script studio: Gemini Pro models (the "latest" alias, then newest first),
         * then Gemini Flash as the backup. Works with whatever names Google currently offers on the key.
         */
        /**
         * Speed (3.16): Gemini 3 and newer think at "high" by default, which made every script step slow. Research and
         * checks use "low" (Google Search does the work). 3.18, measured on the owner's paid key with the
         * app's real prompts (gemini-3.8-flash): research 90 s at the default vs 19 s at "low"; script 34 s default,
         * 61 s "medium", 17 s "low" with the same quality, so every step uses "low". Gemini 2.5 takes a token budget instead.
         */
        fun thinkingConfig(model: String, level: String?): JSONObject? {
            if (level == null) return null
            val gen = Regex("gemini-(\\d+)(?:\\.(\\d+))?").find(model)?.groupValues ?: return null
            val major = gen[1].toIntOrNull() ?: return null
            return when {
                major >= 3 -> JSONObject().put("thinkingLevel", level)
                major == 2 && gen[2] == "5" && !model.contains("pro") -> JSONObject().put("thinkingBudget", if (level == "low") 512 else 2048)
                else -> null
            }
        }

        fun premiumChain(names: List<String>, preferred: List<String> = emptyList()): List<String> {
            val usable = names.map { it.removePrefix("models/") }.filter { n ->
                n.startsWith("gemini-") && SKIP.none { n.contains(it) } && (n.contains("pro") || isFast(n)) && !n.contains("lite")
            }
            // 3.25 (owner's choice, speed lock): fast Flash models before any Pro, so a briefly unavailable 3.8 Flash
            // falls back to 3.7/3.6 Flash in seconds instead of a slow Pro (measured: 347 s vs ~35 s). Within Flash and
            // within Pro: newest generation first, stable before preview; named families (omni) after the numbered ones.
            val ranked = usable.sortedWith(
                compareByDescending<String> { isFast(it) }
                    .thenByDescending { it == MAIN_MODEL }
                    .thenByDescending { it == "gemini-pro-latest" }
                    .thenBy { Regex("^gemini-\\d").containsMatchIn(it).not() && !it.endsWith("-latest") }
                    .thenByDescending { version(it) }
                    .thenByDescending { it.contains("pro") }
                    .thenBy { it.contains("preview") || it.contains("exp") },
            )
            // The models chosen in Settings (the original app's gemini-3.8-flash) come first when the key has them.
            val chosen = preferred.map { it.trim().removePrefix("models/") }.filter { it.isNotBlank() && !it.contains("lite") && (names.isEmpty() || it in usable) }
            return (chosen + ranked).distinct().ifEmpty { listOf(MAIN_MODEL, PREVIOUS_MAIN, "gemini-pro-latest") }
        }

        /** Fast models for picture checks (Flash-Lite first). */
        fun visionChain(names: List<String>): List<String> {
            val usable = names.map { it.removePrefix("models/") }.filter { n -> n.startsWith("gemini-") && SKIP.none { n.contains(it) } && n.contains("flash") }
            return usable.sortedWith(compareByDescending<String> { it.contains("lite") }.thenByDescending { it.contains("latest") }.thenByDescending { version(it) })
                .ifEmpty { listOf("gemini-flash-lite-latest", "gemini-2.5-flash-lite", "gemini-flash-latest") }
        }

        fun isGemma(model: String) = model.startsWith("gemma")

        fun supportsSearch(model: String) = model.startsWith("gemini")

        private val SKIP = listOf(
            "embedding", "aqa", "imagen", "veo", "tts", "image", "live", "audio", "native", "robotics",
            "computer-use", "vision", "learnlm", "nano", "deep-research", "lyria", "gemma-3n", "-1b-it", "-4b-it", "-2b-it",
        )

        /** Model generation: "gemini-3.8-flash" -> 3.8. */
        private fun version(name: String): Double =
            Regex("(?:gemini|gemma)-(?:[a-z]+-)?(\\d+(?:\\.\\d+)?)").find(name)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

        private fun size(name: String): Int = Regex("(\\d+)b").find(name)?.groupValues?.get(1)?.toIntOrNull() ?: 0

        /**
         * Orders the models a key can use: Gemini Flash (newest first, "latest" aliases first), then
         * Flash-Lite, then Pro, then Gemma (largest first). Image, audio, embedding and tiny models are left out,
         * and so are dated duplicates like "-001".
         */
        fun rank(names: List<String>): List<String> {
            val usable = names.map { it.removePrefix("models/") }.distinct().filter { n ->
                (n.startsWith("gemini-") || n.startsWith("gemma-")) && SKIP.none { n.contains(it) } && !Regex("-\\d{3}$").containsMatchIn(n)
            }
            fun group(n: String): Int = when {
                n.startsWith("gemma") -> 3
                n.contains("flash-lite") -> 1
                isFast(n) -> 0
                else -> 2
            }
            return usable.sortedWith(
                compareBy<String> { group(it) }
                    .thenBy { if (it.contains("latest")) 0 else 1 }
                    .thenByDescending { version(it) }
                    .thenBy { if (it.contains("preview") || it.contains("exp")) 1 else 0 }
                    .thenByDescending { size(it) }
            )
        }

        /** For tests. */
        fun forgetModels() { cachedModels = null }

        data class Quota(val daily: Boolean, val retryMs: Long, val freeTier: Boolean = false)

        /**
         * What the last quota error said about the key: true = a FREE-tier quota ran out (billing is not on for
         * this key; a Gemini Advanced / Google One subscription does not cover the API), false = a paid-tier
         * limit, null = not seen yet.
         */
        @Volatile var keyOnFreeTier: Boolean? = null

        /** The last quota error in plain words (for the log and Settings). */
        @Volatile var lastQuota: String = ""

        /** "quota GenerateRequestsPerDay...-FreeTier (limit 50) on project 123456789" from a 429 body. */
        fun quotaDetail(text: String): String {
            val id = Regex("\"quotaId\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            val limit = Regex("\"quotaValue\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            val project = Regex("projects/(\\d+)|project[_ ]number[\"=: ]+(\\d+)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
            val parts = listOfNotNull(id?.let { "quota $it" }, limit?.let { "limit $it" }, project?.let { "on project $it" })
            return if (parts.isEmpty()) (runCatching { JSONObject(text).getJSONObject("error").getString("message") }.getOrNull() ?: text.take(160)) else parts.joinToString(", ")
        }

        const val BILLING_HELP = "Your Gemini API key is on Google's FREE tier: Gemini Pro allows only a few requests a day there. " +
            "A Gemini Advanced / Google One AI Premium subscription does NOT cover the API. To use Gemini premium for every script, " +
            "Billing is per PROJECT: in aistudio.google.com → API keys, create the key inside your billed project (e.g. \"Gemini Project\") " +
            "and paste that key in Settings. A key from any other project stays on the free tier even when your billing account has credit."

        /** Reads Gemini's 429 details: which quota ran out and how long to wait. */
        fun quotaInfo(text: String): Quota {
            val free = text.contains("free_tier", true) || text.contains("FreeTier", true)
            val err = runCatching { JSONObject(text).getJSONObject("error") }.getOrNull() ?: return Quota(daily = true, retryMs = 0, freeTier = free)
            var daily = false
            var retry = 0L
            val details = err.optJSONArray("details") ?: JSONArray()
            for (i in 0 until details.length()) {
                val d = details.optJSONObject(i) ?: continue
                d.optJSONArray("violations")?.let { v ->
                    for (j in 0 until v.length()) {
                        val id = v.optJSONObject(j)?.optString("quotaId") ?: ""
                        val value = v.optJSONObject(j)?.optString("quotaValue") ?: ""
                        if (id.contains("PerDay", true) || value == "0") daily = true
                    }
                }
                d.optString("retryDelay").takeIf { it.isNotBlank() }?.let { s ->
                    retry = ((s.removeSuffix("s").toDoubleOrNull() ?: 0.0) * 1000).toLong() + 1000
                }
            }
            // 3.37: a bare "quota" 429 is usually a per-minute limit; only "per day"/"daily" wording means the whole day.
            val msg = err.optString("message")
            if (details.length() == 0 && (msg.contains("per day", true) || msg.contains("daily", true))) daily = true
            return Quota(daily, retry, free)
        }

        private val exhausted = ConcurrentHashMap<String, Long>()

        /** Free quotas reset at midnight Pacific time. */
        fun nextReset(): Long =
            ZonedDateTime.now(ZoneId.of("America/Los_Angeles")).toLocalDate().plusDays(1)
                .atStartOfDay(ZoneId.of("America/Los_Angeles")).toInstant().toEpochMilli()

        fun markExhausted(model: String) {
            exhausted[model] = nextReset()
        }

        /** A per-minute limit: skip this model for three minutes only. */
        fun markResting(model: String) {
            exhausted[model] = System.currentTimeMillis() + 3 * 60_000L
        }

        fun exhaustedToday(model: String): Boolean {
            val until = exhausted[model] ?: return false
            if (System.currentTimeMillis() >= until) {
                exhausted.remove(model)
                return false
            }
            return true
        }

        /** For tests. */
        fun forgetQuotas() = exhausted.clear()

        /** For tests: when [model] may be tried again (0 = now). */
        fun skippedUntil(model: String): Long = exhausted[model] ?: 0
    }
}

/** Reads the JSON object out of a model reply, tolerating code fences and stray text. */
fun extractJson(text: String): JSONObject {
    val t = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
    runCatching { return JSONObject(t) }
    val a = t.indexOf('{')
    val b = t.lastIndexOf('}')
    if (a >= 0 && b > a) runCatching { return JSONObject(t.substring(a, b + 1)) }
    // 3.47: free AIs wrap the JSON in chatter, add a sponsor line with braces, leave trailing commas or stop mid-reply.
    JsonRepair.find(t)?.let { return it }
    throw GeminiError("The script came back in a shape that could not be read")
}

/** 3.47: finds the script object inside a messy free-AI reply (balanced braces, trailing commas, a cut-off ending). */
object JsonRepair {
    fun find(text: String): JSONObject? {
        val t = Regex("```(?:json)?").replace(text, "")
        var best: JSONObject? = null
        var i = t.indexOf('{')
        var tries = 0
        while (i >= 0 && tries < 40) {
            tries++
            val end = matching(t, i)
            val piece = if (end > 0) t.substring(i, end + 1) else closeCut(t.substring(i))
            val o = parse(piece)
            if (o != null) {
                if (o.has("scenes")) return o
                if (best == null || o.length() > best.length()) best = o
                if (end > 0) { i = t.indexOf('{', end + 1); continue }
            }
            i = t.indexOf('{', i + 1)
        }
        return best
    }

    private fun parse(s: String): JSONObject? =
        runCatching { JSONObject(s) }.getOrNull() ?: runCatching { JSONObject(s.replace(Regex(",\\s*([}\\]])"), "$1")) }.getOrNull()

    /** Index of the brace closing the one at [start], skipping strings; -1 when the text stops first. */
    fun matching(t: String, start: Int): Int {
        var depth = 0; var inStr = false; var esc = false
        for (k in start until t.length) {
            val c = t[k]
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) { '"' -> inStr = true; '{', '[' -> depth++; '}', ']' -> { depth--; if (depth == 0) return k } }
        }
        return -1
    }

    /** A reply that stopped mid-way: keep everything up to the last finished item and close the open brackets. */
    fun closeCut(s: String): String {
        val cut = s.lastIndexOf('}').takeIf { it > 0 } ?: return s
        val body = s.substring(0, cut + 1)
        val stack = ArrayDeque<Char>(); var inStr = false; var esc = false
        for (c in body) {
            if (inStr) { if (esc) esc = false else if (c == '\\') esc = true else if (c == '"') inStr = false; continue }
            when (c) { '"' -> inStr = true; '{' -> stack.addLast('}'); '[' -> stack.addLast(']'); '}', ']' -> if (stack.isNotEmpty()) stack.removeLast() }
        }
        return body + stack.reversed().joinToString("")
    }
}
