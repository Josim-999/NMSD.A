package com.videostudio.app.ai

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * A free AI service with the common "OpenAI-compatible" chat API. Used for scripts when Gemini's
 * free quota is used up. Each has its own free daily allowance, so together they add thousands of
 * scripts a day. Only text generation (no Google Search), the script prompt already asks for JSON.
 */
data class BackupProvider(
    val id: String,
    val name: String,
    /** Base URL ending before /chat/completions. */
    val base: String,
    val key: String,
    /** Models to try first, best first; the rest are found by asking the service for its list. */
    val preferred: List<String>,
    /** Keep only these from the service's model list (e.g. OpenRouter's free ones). */
    val listFilter: (JSONObject) -> Boolean = { true },
    /** Where the key is made (shown in Settings). */
    val keyPage: String = "",
    val needsKey: Boolean = true,
    /** How many of its models to try before moving on (each model has its own quota on some services). 3.26: 6. */
    val maxModels: Int = 6,
    /** 3.42: path after the base for a chat call. Most are "/chat/completions"; Pollinations' keyless route is "/openai". */
    val chatPath: String = "/chat/completions",
) {
    val usable: Boolean get() = !needsKey || key.isNotBlank()
}

class BackupAi(
    private val providers: List<BackupProvider>,
    private val notice: (String) -> Unit = {},
    /** Stop trying more services after this time (ms since epoch). */
    private val deadline: Long = Long.MAX_VALUE,
    /** 3.47: the compact prompt for the no-key services (null = the same prompt for all). */
    private val compact: String? = null,
    /** 3.51: best of 3 — the playbook score of a script reply (null = the first answer wins, as before). */
    private val bestOf: ((String) -> Int)? = null,
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(50, TimeUnit.SECONDS)
        // A script answer takes 10-40 s; a service that needs longer is overloaded: skip it.
        .callTimeout(55, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    /** All the free keys from Settings. */
    data class Keys(
        val zai: String = "", val nvidia: String = "", val groq: String = "", val alibaba: String = "",
        val mistral: String = "", val openRouter: String = "", val siliconFlow: String = "",
        val cloudflareAccount: String = "", val cloudflareToken: String = "", val pollinations: String = "",
        // 3.23: more free providers from the awesome-free-llm-apis list (freellm.net, Nov 2026).
        val llm7: String = "", val modelScope: String = "", val openCode: String = "", val kilo: String = "",
        val gonka: String = "", val ollama: String = "", val cohere: String = "", val agnes: String = "",
        val chutes: String = "", val glhf: String = "", val xai: String = "", val ovh: String = "",
        // 3.26: more free tiers.
        val cerebras: String = "", val sambanova: String = "", val huggingface: String = "", val github: String = "", val scaleway: String = "",
        val keyless: Boolean = true,
    )

    /** A refusal for now. [waitMs] is the service's own "retry after" when it gave one (3.46), else [minutes]. */
    private class TooLong : Exception("request too large")
    private class Busy(msg: String, val minutes: Long, val waitMs: Long = minutes * 60_000) : Exception(msg)

    /** Tries each provider in turn (up to [BackupProvider.maxModels] models each). Null when none could answer. */
    fun generate(prompt: String, valid: (String) -> Boolean = { true }, lite: String = compact ?: prompt): GeminiReply? {
        val problems = java.util.Collections.synchronizedList(ArrayList<String>())
        for (p in providers.filter { it.usable }) {
            tryProvider(p, prompt, valid, problems, lite)?.let { return it }
            if (System.currentTimeMillis() > deadline) break
        }
        if (problems.isNotEmpty()) notice("Backup AI could not answer: ${problems.takeLast(8).joinToString("; ")}")
        return null
    }

    /**
     * 3.26: asks [width] free services at the same time and keeps the first usable script, then the next group; so
     * putting free AIs first does not make scripts slower. Each service still rotates through its own models.
     */
    fun race(
        prompt: String, valid: (String) -> Boolean = { true }, width: Int = 3, lite: String = compact ?: prompt,
        /** 3.51 (owner's choice): best of 3. With a scorer, the writers already running get [BEST_OF_GRACE_MS] more to
         *  finish and the highest-scoring script wins; no new writer starts after the first answer, so it never stops a script. */
        score: ((String) -> Int)? = bestOf,
    ): GeminiReply? {
        val ready = noKeyOrder(providers.filter { it.usable && !resting(it.id) })
        if (ready.isEmpty()) return null
        val problems = java.util.Collections.synchronizedList(ArrayList<String>())
        val w = width.coerceAtLeast(1)
        val pool = java.util.concurrent.Executors.newFixedThreadPool(w)
        try {
            // 3.46: still three at a time, but as a sliding window: the moment one service gives up (busy, no key, wrong
            // model) the next one starts, so a quick refusal never leaves a slot idle while a slow writer is still thinking.
            val done = java.util.concurrent.ExecutorCompletionService<GeminiReply?>(pool)
            val queue = ArrayDeque(ready)
            var running = 0
            while (running < w && queue.isNotEmpty()) { val p = queue.removeFirst(); done.submit { tryProvider(p, prompt, valid, problems, lite) }; running++ }
            while (running > 0) {
                val left = deadline - System.currentTimeMillis()
                if (left <= 0) break
                val f = done.poll(minOf(left, 120_000L), TimeUnit.MILLISECONDS) ?: break
                running--
                val got = runCatching { f.get() }.getOrNull()
                if (got != null) {
                    if (score == null || running == 0) return pickBest(listOfNotNull(got), score)
                    return pickBest(listOf(got) + waitForOthers(done, running, score), score)
                }
                if (queue.isNotEmpty() && System.currentTimeMillis() < deadline) {
                    val p = queue.removeFirst(); done.submit { tryProvider(p, prompt, valid, problems, lite) }; running++
                }
            }
        } finally { pool.shutdownNow() }
        if (problems.isNotEmpty()) notice("Free AIs could not answer: ${problems.takeLast(8).joinToString("; ")}")
        return null
    }

    /** 3.51: the other writers still running get a short grace to finish; whatever answers in time joins the vote. */
    private fun waitForOthers(
        done: java.util.concurrent.ExecutorCompletionService<GeminiReply?>, running: Int, score: (String) -> Int,
    ): List<GeminiReply> {
        val out = ArrayList<GeminiReply>()
        val end = minOf(deadline, System.currentTimeMillis() + BEST_OF_GRACE_MS)
        var left = running
        while (left > 0) {
            val wait = end - System.currentTimeMillis()
            if (wait <= 0) break
            val f = done.poll(wait, TimeUnit.MILLISECONDS) ?: break
            left--
            runCatching { f.get() }.getOrNull()?.let { out += it }
        }
        return out
    }

    /** One service: its best models in turn until one writes a usable answer. */
    private fun tryProvider(p: BackupProvider, prompt: String, valid: (String) -> Boolean, problems: MutableList<String>, lite: String = prompt): GeminiReply? {
        if (resting(p.id)) return null
        // 3.47: no-key tiers get the compact prompt (they refuse or time out on the long one); keyed services the full one.
        var ask = if (noKey(p)) lite else prompt
        for (model in models(p).take(p.maxModels)) {
            if (System.currentTimeMillis() > deadline || Thread.currentThread().isInterrupted) return null
            if (resting(p.id + "/" + model)) continue
            try {
                notice("Writing with ${p.name} ($model)…")
                val text = try { chat(p, model, ask) } catch (e: TooLong) {
                    if (ask == lite) throw IllegalStateException("request too large even when short")
                    ask = lite; chat(p, model, ask)
                } catch (e: Busy) {
                    // 3.46: a no-key service that says "one reply every 45 s, retry after 17 s" is waited out, not dropped.
                    if (e.waitMs > SHORT_WAIT_MS || System.currentTimeMillis() + e.waitMs + 15_000 > deadline) throw e
                    notice("${p.name} asks to wait ${(e.waitMs + 999) / 1000}s; waiting, then trying it again…")
                    Thread.sleep(e.waitMs + 500)
                    chat(p, model, ask)
                }
                if (!valid(text)) {
                    val flat = text.replace(Regex("\\s+"), " ")
                    problems.add("${p.name} $model: answer was not a usable script (${flat.length} chars: ${flat.take(70)} … ${flat.takeLast(50)})"); continue
                }
                return GeminiReply(text, emptyList(), "${p.name} · $model")
            } catch (e: Busy) {
                // A whole-account limit rests the provider; a model limit rests just that model. 3.46: rested exactly as long
                // as the service asked (45 s means 45 s, not 12 hours), so no-key AIs come back for the next script.
                restMs(if (e.minutes >= 60) p.id else p.id + "/" + model, e.waitMs)
                problems.add("${p.name}: ${e.message}")
                if (e.minutes >= 60) return null
            } catch (e: InterruptedException) {
                return null
            } catch (e: java.io.InterruptedIOException) {
                // Too slow (timed out): rest this service for a while so the next script does not wait on it again.
                // 3.46: 5 minutes, not 20, so a passing slow spell never sidelines a no-key writer for most of an hour.
                rest(p.id, 5)
                problems.add("${p.name} $model: too slow")
                return null
            } catch (e: Exception) {
                problems.add("${p.name} $model: ${e.message}")
            }
        }
        return null
    }

    private fun chat(p: BackupProvider, model: String, prompt: String): String {
        val body = JSONObject()
            .put("model", model)
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
            .put("temperature", 0.8)
            .put("max_tokens", 6000)
        // 3.39: Pollinations' free keyless tier is friendlier with a referrer; harmless to the others.
        if (p.id == "pollinations") body.put("referrer", "videostudio")
        val req = Request.Builder().url(p.base.trimEnd('/') + p.chatPath)
            .header("User-Agent", "VideoStudioApp/2.0 (Android)")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
        if (p.key.isNotBlank()) req.header("Authorization", "Bearer ${p.key}")
        if (p.id == "openrouter") { req.header("X-Title", "Video Studio"); req.header("HTTP-Referer", "https://videostudio.app") }
        var retryAfter: String? = null
        val (code, text) = http.newCall(req.build()).execute().use { retryAfter = it.header("Retry-After"); it.code to (it.body?.string() ?: "") }
        when {
            code == 200 -> {
                val o = runCatching { JSONObject(text) }.getOrNull() ?: throw IllegalStateException("unreadable answer")
                val msg = o.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                return answerText(msg) ?: throw IllegalStateException("empty answer")
            }
            code == 429 || code == 402 || code == 503 -> throw busyFrom(code, text, retryAfter)
            code == 401 || code == 403 -> throw Busy("the key was not accepted", 24 * 60)
            code == 413 -> throw TooLong()
            code == 404 || code == 400 -> throw IllegalStateException("model not usable ($code)")
            else -> throw IllegalStateException("answered $code")
        }
    }

    /** The provider's preferred models that it really offers, then its other chat models. */
    private fun models(p: BackupProvider): List<String> {
        val listed = modelCache.getOrPut(p.id) {
            runCatching {
                val req = Request.Builder().url(p.base.trimEnd('/') + "/models").header("User-Agent", "VideoStudioApp/2.0 (Android)")
                if (p.key.isNotBlank()) req.header("Authorization", "Bearer ${p.key}")
                http.newCall(req.build()).execute().use { r ->
                    if (!r.isSuccessful) return@use emptyList()
                    val raw = r.body?.string() ?: ""
                    val arr = runCatching { JSONObject(raw).optJSONArray("data") }.getOrNull()
                        ?: runCatching { JSONArray(raw) }.getOrNull() ?: JSONArray()
                    (0 until arr.length()).mapNotNull { i ->
                        val o = arr.optJSONObject(i) ?: return@mapNotNull arr.optString(i).takeIf { it.isNotBlank() }
                        if (!p.listFilter(o)) null else o.optString("id").ifBlank { o.optString("name") }.takeIf { it.isNotBlank() }
                    }.filter { id -> SKIP.none { id.contains(it, true) } }
                }
            }.getOrDefault(emptyList())
        }
        if (listed.isEmpty()) return p.preferred
        val pref = p.preferred.filter { it in listed }
        return (pref + listed.filter { it !in pref }.sortedByDescending { score(it) }).distinct()
    }

    companion object {
        /** 3.51: how long the other two writers may still take once the first script is in (best of 3). */
        const val BEST_OF_GRACE_MS = 20_000L

        /** 3.51: the highest-scoring reply (the first one on a tie, so a lone answer is always used). */
        fun pickBest(replies: List<GeminiReply>, score: ((String) -> Int)?): GeminiReply? {
            if (score == null || replies.size < 2) return replies.firstOrNull()
            return replies.withIndex().maxWithOrNull(compareBy<IndexedValue<GeminiReply>> { runCatching { score(it.value.text) }.getOrDefault(-1) }
                .thenByDescending { it.index })?.value
        }
        private val SKIP = listOf("whisper", "tts", "guard", "embed", "vision", "audio", "image", "moderation", "rerank", "ocr", "transcribe")
        private val modelCache = ConcurrentHashMap<String, List<String>>()
        private val restingUntil = ConcurrentHashMap<String, Long>()

        fun rest(key: String, minutes: Long) { restingUntil[key] = System.currentTimeMillis() + minutes * 60_000 }
        fun restMs(key: String, ms: Long) { restingUntil[key] = System.currentTimeMillis() + ms.coerceAtLeast(1_000) }

        /** 3.46: a "retry after" this short is waited out inside the same try (Pollinations' no-key gap is 45 s). */
        const val SHORT_WAIT_MS = 50_000L

        /**
         * 3.46: the answer text. Thinking models (gpt-oss, Nemotron, Qwen3…) on the no-key tiers sometimes put the whole
         * reply in "reasoning"/"reasoning_content" and leave "content" empty; that answer used to be thrown away.
         */
        fun answerText(msg: JSONObject?): String? {
            if (msg == null) return null
            val content = msg.optString("content").takeIf { msg.has("content") && !msg.isNull("content") }.orEmpty()
            if (content.isNotBlank()) return content
            for (k in listOf("reasoning_content", "reasoning")) {
                val r = msg.optString(k).takeIf { msg.has(k) && !msg.isNull(k) }.orEmpty()
                if (r.isNotBlank()) {
                    // Prefer the last JSON object in the thinking (the finished script), else the thinking itself.
                    val end = r.lastIndexOf('}')
                    if (end > 0) {
                        var depth = 0
                        for (i in end downTo 0) {
                            if (r[i] == '}') depth++ else if (r[i] == '{') { depth--; if (depth == 0) return r.substring(i, end + 1) }
                        }
                    }
                    return r
                }
            }
            return null
        }

        /**
         * 3.46: how long a refusal really lasts. Reads the service's own wait (Retry-After header, "retry_after" field,
         * "retry after 17s", "1 reply every 45 seconds"); only a clear daily/monthly limit rests for hours. A 402 alone is
         * no longer "used up for the day": Pollinations' no-key tier answers 402 for its 45-second gap.
         */
        internal fun busyFrom(code: Int, text: String, retryAfterHeader: String?): Exception {
            val seconds = retryAfterHeader?.trim()?.toLongOrNull()
                ?: Regex("\"retry_after\"\\s*:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull()
                ?: Regex("retry (?:after|in) (\\d+)\\s*(?:s\\b|sec|second)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toLongOrNull()
                ?: Regex("every (\\d+)\\s*(?:s\\b|sec|second)", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.toLongOrNull()
            if (seconds != null && seconds in 1..86_400) {
                val min = (seconds + 59) / 60
                return Busy(if (seconds <= 120) "busy for ${seconds}s" else "free limit reached for ${min} min", min, seconds * 1000)
            }
            val daily = Regex("per day|daily|a day|/day|today|monthly|per month", RegexOption.IGNORE_CASE).containsMatchIn(text)
            if (daily) return Busy("daily free limit reached", 12 * 60)
            if (code == 503) return Busy("down for a moment", 2)
            return Busy("busy", 3)
        }

        /**
         * 3.46: the no-key writers in the order that answered best in live tests (2026-12-10): Pollinations (a full
         * script in ~6 s) first, the owner's own keyed services next, then Kilo, OVH, LLM7, OpenCode, OpenRouter, AI Horde.
         */
        val NO_KEY_ORDER = listOf("pollinations", "kilo", "ovh", "llm7", "opencode", "openrouter", "aihorde")
        fun noKey(p: BackupProvider) = p.key.isBlank() || p.id == "aihorde"
        fun noKeyOrder(list: List<BackupProvider>): List<BackupProvider> {
            val fastest = list.filter { it.id == "pollinations" && noKey(it) }
            val keyed = list.filter { !noKey(it) }
            val rest = list.filter { noKey(it) && it.id != "pollinations" }.sortedBy { NO_KEY_ORDER.indexOf(it.id).let { i -> if (i < 0) 99 else i } }
            return fastest + keyed + rest
        }
        fun resting(key: String): Boolean {
            val until = restingUntil[key] ?: return false
            if (System.currentTimeMillis() >= until) { restingUntil.remove(key); return false }
            return true
        }

        /** Bigger models write better scripts. */
        fun score(id: String): Int {
            val size = Regex("(\\d+)b", RegexOption.IGNORE_CASE).find(id)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val known = listOf("gpt-oss-120b", "deepseek", "qwen3", "llama-4", "kimi", "llama-3.3-70b", "mistral-large", "mistral-medium", "gemma-3-27b")
            return (if (known.any { id.contains(it, true) }) 1000 else 0) + size
        }

        fun forget() { modelCache.clear(); restingUntil.clear() }

        /** 3.46: how soon any of these services is free again (0 = one is ready now); lets a job retry in minutes, not 40. */
        fun soonestReadyInMs(list: List<BackupProvider>): Long {
            val now = System.currentTimeMillis()
            return list.filter { it.usable }.minOfOrNull { p -> ((restingUntil[p.id] ?: now) - now).coerceAtLeast(0) } ?: Long.MAX_VALUE
        }


        /** Services that have big free room: tried before Gemini so Gemini's small quota is kept for research. */
        val BIG = setOf("zai", "nvidia")

        /** Every free service, in the order they are tried. */
        fun all(k: Keys) = listOf(
            BackupProvider(
                "zai", "Z.ai GLM", "https://api.z.ai/api/paas/v4", k.zai,
                listOf("glm-4.7-flash", "glm-4.7", "glm-4.5-flash", "glm-4.5-air"), listFilter = { false },
                keyPage = "https://z.ai/manage-apikey/apikey-list",
            ),
            BackupProvider(
                "nvidia", "NVIDIA", "https://integrate.api.nvidia.com/v1", k.nvidia,
                // Best free writers first (creative-writing rankings: Kimi, DeepSeek, GLM, Qwen).
                listOf("moonshotai/kimi-k2.6", "z-ai/glm-5.3-flash", "poolside/laguna-xs-2.1", "moonshotai/kimi-k2-instruct", "deepseek-ai/deepseek-v3.1", "qwen/qwen3-235b-a22b", "openai/gpt-oss-120b", "meta/llama-3.3-70b-instruct"),
                keyPage = "https://build.nvidia.com", maxModels = 10,
            ),
            BackupProvider(
                "groq", "Groq", "https://api.groq.com/openai/v1", k.groq,
                listOf("openai/gpt-oss-120b", "moonshotai/kimi-k2-instruct", "qwen/qwen3-32b", "meta-llama/llama-4-maverick-17b-128e-instruct", "openai/gpt-oss-20b"),
                keyPage = "https://console.groq.com/keys", maxModels = 4,
            ),
            // 3.23: strongest free writers from the awesome-free-llm-apis list first (DeepSeek V4, GLM-5.3, Mistral Large 4,
            // Kimi, Nemotron), then the rest. All are only used when the paid Gemini key cannot answer, so the script
            // speed lock is untouched.
            BackupProvider(
                "llm7", "LLM7.io", "https://api.llm7.io/v1", k.llm7,
                // 3.45: our 3 Dec test found its named models need the free token, but the awesome-free-llm-apis list
                // (updated 7 Dec) still sees the "turbo" gpt-oss:20b answer with no key: try just that one (a refusal rests it).
                if (k.llm7.isBlank()) listOf("gpt-oss:20b") else listOf("deepseek-v4-pro", "glm-5.3-flash", "DeepSeek-V4-Flash-0731"),
                keyPage = "https://token.llm7.io", maxModels = 8, needsKey = !k.keyless && k.llm7.isBlank(),
                listFilter = if (k.llm7.isBlank()) ({ _ -> false }) else ({ _ -> true }),
            ),
            // 3.26: more free tiers, tried in parallel groups with the others.
            BackupProvider(
                "cerebras", "Cerebras", "https://api.cerebras.ai/v1", k.cerebras,
                listOf("gpt-oss-120b", "qwen-3-235b-a22b-instruct-2507", "llama-3.3-70b"),
                keyPage = "https://cloud.cerebras.ai/",
            ),
            BackupProvider(
                "sambanova", "SambaNova", "https://api.sambanova.ai/v1", k.sambanova,
                listOf("DeepSeek-V3.1", "gpt-oss-120b", "Meta-Llama-3.3-70B-Instruct"),
                keyPage = "https://cloud.sambanova.ai/apis",
            ),
            BackupProvider(
                "huggingface", "Hugging Face", "https://router.huggingface.co/v1", k.huggingface,
                listOf("deepseek-ai/DeepSeek-V3.1", "moonshotai/Kimi-K2-Instruct", "openai/gpt-oss-120b"),
                keyPage = "https://huggingface.co/settings/tokens", maxModels = 8,
            ),
            BackupProvider(
                "github", "GitHub Models", "https://models.github.ai/inference", k.github,
                listOf("openai/gpt-4.1", "deepseek/DeepSeek-V3-0324", "openai/gpt-4.1-mini"), listFilter = { false },
                keyPage = "https://github.com/settings/tokens",
            ),
            BackupProvider(
                "scaleway", "Scaleway", "https://api.scaleway.ai/v1", k.scaleway,
                listOf("gpt-oss-120b", "qwen3-235b-a22b-instruct-2507", "llama-3.3-70b-instruct"),
                keyPage = "https://console.scaleway.com/generative-api/models",
            ),
            BackupProvider(
                "modelscope", "ModelScope", "https://api-inference.modelscope.cn/v1", k.modelScope,
                listOf("deepseek-ai/DeepSeek-V4.1-Flash", "nex-agi/Nex-N2.5-Pro", "Qwen/Qwen3-235B-A22B"),
                keyPage = "https://modelscope.cn/my/myaccesstoken",
            ),
            BackupProvider(
                "opencode", "OpenCode Zen", "https://opencode.ai/zen/v1", k.openCode,
                // 3.45: OpenCode Zen's promotional "-free" routes answer with no key (they come and go; tried with the rest).
                // 3.46: the "-free" routes live on 2026-12-10 (the app also reads the live list and keeps any "-free" one).
                if (k.openCode.isBlank()) listOf("deepseek-v4.1-flash-free", "nemotron-3.5-lightning-free", "mimo-v2.6-flash-free", "muse-ember-1.1-free", "hy4-flash-free", "flint-v1.1-free")
                else listOf("mistral-large-4", "deepseek-v4.1-flash"),
                keyPage = "https://opencode.ai/auth", needsKey = !k.keyless && k.openCode.isBlank(),
                listFilter = if (k.openCode.isBlank()) ({ o -> o.optString("id").endsWith("-free") }) else ({ _ -> true }),
            ),
            BackupProvider(
                "gonka", "Gonka Broker", "https://proxy.gonkabroker.com/v1", k.gonka,
                listOf("zai-org-glm-5-3-flash", "deepseek-ai-deepseek-v4-flash-0731", "minimaxai-minimax-m2-7"),
                keyPage = "https://app.gonkabroker.com/signup",
            ),
            BackupProvider(
                "ollama", "Ollama Cloud", "https://ollama.com/v1", k.ollama,
                listOf("deepseek-v4-pro:0813", "minimax-m3"),
                keyPage = "https://ollama.com/settings/keys",
            ),
            // 3.41: Kilo's gateway serves its free models anonymously too (no key, ~200/hr per IP), so keyless users get it.
            // 3.44: the no-key route is the same api.kilo.ai gateway (checked 2026-12); the old ai-gateway host went quiet.
            BackupProvider(
                "kilo", "Kilo Code",
                "https://api.kilo.ai/api/gateway", k.kilo,
                // 3.46: refreshed from the live no-key list (2026-12-10); kilo-auto/free and nemotron lightning answered live.
                listOf("kilo-auto/free", "nvidia/nemotron-3.5-lightning:free", "meta/muse-ember-1.1:free", "google/gemma-4-31b-it:free",
                    "nvidia/nemotron-3.5-super-vl:free", "nvidia/nemotron-3-ultra-550b-a55b:free", "recursive/flint-v1.1:free", "openrouter/free"),
                maxModels = 9,
                listFilter = { it.optString("id").contains("free") }, keyPage = "https://app.kilo.ai/profile",
                needsKey = !k.keyless && k.kilo.isBlank(),
            ),
            BackupProvider(
                "cohere", "Cohere", "https://api.cohere.com/compatibility/v1", k.cohere,
                listOf("command-a-03-2025", "command-r-plus", "command-r"), listFilter = { false },
                keyPage = "https://dashboard.cohere.com/api-keys",
            ),
            BackupProvider(
                "agnes", "Agnes AI", "https://apihub.agnes-ai.com/v1", k.agnes,
                listOf("agnes-3.0-flash", "agnes-2.5-flash"), listFilter = { false },
                keyPage = "https://platform.agnes-ai.com/settings/apiKeys",
            ),
            BackupProvider(
                "xai", "Grok (xAI)", "https://api.x.ai/v1", k.xai,
                listOf("grok-2", "grok-2-mini"),
                keyPage = "https://console.x.ai/",
            ),
            BackupProvider(
                "chutes", "Chutes.ai", "https://api.chutes.ai/v1", k.chutes,
                listOf("deepseek-ai/DeepSeek-R1", "meta-llama/Meta-Llama-3.1-70B-Instruct"),
                keyPage = "https://chutes.ai/",
            ),
            BackupProvider(
                "glhf", "Glhf.chat", "https://glhf.chat/api/openai/v1", k.glhf,
                listOf("hf:meta-llama/Meta-Llama-3.1-70B-Instruct", "hf:mistralai/Mixtral-8x7B-Instruct-v0.1"), listFilter = { false },
                keyPage = "https://glhf.chat/",
            ),
            BackupProvider(
                "ovh", "OVHcloud AI", "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", k.ovh,
                // 3.44: catalog names (case matters); the no-key limit is 2/min per model, so more models = more scripts.
                listOf("Qwen3.5-397B-A17B", "gpt-oss-120b", "Meta-Llama-3_3-70B-Instruct", "Qwen3.6-27B", "Mistral-Small-3.2-24B-Instruct-2506", "Qwen3.8-27B",
                    "Mistral-Nemo-Instruct-2407", "gpt-oss-20b", "Qwen3.5-9B"),
                keyPage = "https://www.ovhcloud.com/en/public-cloud/ai-endpoints/catalog/", needsKey = !k.keyless && k.ovh.isBlank(), maxModels = 9,
            ),
            BackupProvider(
                "alibaba", "Alibaba Qwen", "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", k.alibaba,
                listOf("qwen-plus", "qwen-turbo", "qwen-flash", "qwen-max", "qwen3-235b-a22b", "qwen3-32b"), listFilter = { false },
                keyPage = "https://modelstudio.console.alibabacloud.com/", maxModels = 6,
            ),
            BackupProvider(
                "mistral", "Mistral", "https://api.mistral.ai/v1", k.mistral,
                listOf("mistral-medium-latest", "mistral-medium-3-5-128b", "mistral-small-latest", "mistral-small-4"), listFilter = { false },
                keyPage = "https://console.mistral.ai/api-keys",
            ),
            BackupProvider(
                "openrouter", "OpenRouter", "https://openrouter.ai/api/v1", k.openRouter,
                // 3.44: refreshed to the free models live in 2026-12; "openrouter/free" lets OpenRouter pick any free model that is up.
                listOf("google/gemma-4-31b-it:free", "nvidia/nemotron-3.5-super-vl:free", "nvidia/nemotron-3.5-lightning:free", "google/gemma-4-26b-a4b-it:free", "particle-ai/particle-1:free", "recursive/flint-v1.1:free", "openrouter/free", "openai/gpt-oss-120b:free"),
                listFilter = { it.optString("id").let { id -> id.endsWith(":free") || id == "openrouter/free" } },
                keyPage = "https://openrouter.ai/keys", maxModels = 10,
                // 3.41: OpenRouter's ":free" models are callable anonymously (no key, ~2/min per IP), so keyless users get them.
                needsKey = !k.keyless && k.openRouter.isBlank(),
            ),
            BackupProvider(
                "siliconflow", "SiliconFlow", "https://api.siliconflow.com/v1", k.siliconFlow,
                listOf("Qwen/Qwen3-8B", "THUDM/GLM-4-9B-0414", "Qwen/Qwen2.5-7B-Instruct"), listFilter = { false },
                keyPage = "https://cloud.siliconflow.com/account/ak",
            ),
            BackupProvider(
                "cloudflare", "Cloudflare", "https://api.cloudflare.com/client/v4/accounts/${k.cloudflareAccount.trim()}/ai/v1",
                if (k.cloudflareAccount.isBlank()) "" else k.cloudflareToken,
                listOf("@cf/zai-org/glm-5.3", "@cf/deepseek-ai/deepseek-v4.1-flash-1017", "@cf/openai/gpt-oss-120b", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "@cf/qwen/qwen3-30b-a3b-fp8"), listFilter = { false },
                keyPage = "https://dash.cloudflare.com/profile/api-tokens",
            ),
            // 3.42: Pollinations' keyless route is the legacy text host + "/openai" (gen.pollinations.ai now wants a key),
            // so point the no-key tier back at the route that still answers anonymously.
            BackupProvider(
                "pollinations", "Pollinations",
                if (k.keyless && k.pollinations.isBlank()) "https://text.pollinations.ai" else "https://gen.pollinations.ai/v1",
                k.pollinations,
                // 3.46: the anonymous tier serves "openai-fast" (a full script in ~6 s live); "openai" maps to the same writer.
                if (k.keyless && k.pollinations.isBlank()) listOf("openai-fast", "openai") else listOf("openai-fast", "gpt-oss", "ovh-reasoning", "openai"), listFilter = { false },
                keyPage = "https://enter.pollinations.ai", needsKey = !k.keyless,
                chatPath = if (k.keyless && k.pollinations.isBlank()) "/openai" else "/chat/completions",
            ),
            // 3.42: AI Horde — a community, no-account OpenAI-compatible endpoint. "0000000000" is its public anonymous
            // placeholder (not anyone's private key); anonymous runs are lowest priority, so it is tried last and its
            // slowness never holds up the faster free writers. Always usable, needs nothing from the owner.
            BackupProvider(
                "aihorde", "AI Horde", "https://oai.aihorde.net/v1", if (k.keyless) "0000000000" else "",
                listOf("koboldcpp/gemma-4-E4B-it", "aphrodite/deepseek-ai/DeepSeek-V3.1"),
                keyPage = "https://aihorde.net/register", maxModels = 2,
            ),
        )

        /** Kept for older callers and tests. */
        fun providers(groq: String, openRouter: String, mistral: String, nvidia: String, keyless: Boolean) =
            all(Keys(groq = groq, openRouter = openRouter, mistral = mistral, nvidia = nvidia, keyless = keyless))
                .filter { it.id in setOf("groq", "nvidia", "mistral", "openrouter", "pollinations") }
                .sortedBy { listOf("groq", "nvidia", "mistral", "openrouter", "pollinations").indexOf(it.id) }

        /** "ready", "resting until …" or "no key", for the Settings panel. */
        fun status(p: BackupProvider): String {
            if (!p.usable) return "no key"
            val until = restingUntil[p.id] ?: return "ready"
            return if (System.currentTimeMillis() >= until) "ready" else "resting until " +
                java.time.format.DateTimeFormatter.ofPattern("h:mm a").format(java.time.Instant.ofEpochMilli(until).atZone(java.time.ZoneId.systemDefault()))
        }
    }
}
