package com.videostudio.app.cloud

import android.content.Context
import com.videostudio.app.App
import com.videostudio.app.data.Project
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.MGF1ParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.Mac
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread

/**
 * 3.35 (owner: "if I go offline or minimise the app, I must come back to the work done; use free online servers"):
 * the zero-setup free cloud. Nothing to set up, no token: the moment a video starts, the phone drops the job,
 * encrypted, on a free relay (ntfy.sh). An always-on free worker (GitHub Actions in the owner's public repository,
 * a virtual Android phone running this same app) picks it up within seconds and makes the whole video: script,
 * voice, pictures, 3D and render. The finished video is left encrypted as a download, and the phone brings it home by
 * itself (the watchdog checks every few minutes, the moment the phone is online again and on every app start), so the
 * phone can be offline, minimised or switched off the whole time. Whichever finishes first wins.
 *
 * Privacy: each job has its own random key. Only the owner's worker can have that key unwrapped (the key opener on
 * Vercel checks GitHub's signed proof of the workflow), so the relay, the logs and the public download see only
 * encrypted bytes. Social sign-ins are never sent (CloudSettings skips them).
 */
object FreeCloud {
    const val QUEUE = "vs-q-65a1470dd4702b027f573309"
    @Volatile var ntfy = "https://ntfy.sh"
    @Volatile var results = "https://github.com/Josim-999/NMSD.A/releases/download"
    /** The key opener's RSA-3072 public key (the private key exists only on the key opener). */
    const val PUBLIC_KEY = "MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEAncjGjQ6SBO22M03D2JBR6xtpIgWS4YSRsjcOFlD1nMS4U5QJBBghrDpFCgQXUiuXIfoekwbX4TEIyv4pU9OkZpDINMfvYYz5KM/paiQJ05IVv70/rk9P0nfC6luze987fgT2US+mrzXKvGijijKCz7jvCsCnvGNMrW7Q4tE974zi05urAKWLT5MH46bbO5C9hUIGijsfGemE1n6do4wccEuwrfO0kkoRro0t9HBkdUv89WKhjqotrd3+HqZlsEMLIWNynJiKmDcnoWDO+vVQ0GmqG6q035c9JtA4TuYcdLEo8Ru2E+PD94RhAiKjVpRRuU9e/rRtx8qOe7xrp9wUoLgw6FzLZlwBAvohXcB5RnlCA+wWfKM7z0aquUxgozXnQeWoabWuxcS7xYmls6QMW0Kbik3nHt4w3mieK5FKqCm7LoysloeEI1X2CrEvAeylhmW0tJDYTtEWOK8eVMcbjiDULaBqZdHjFWBQY9ceo7cvSCw2ReINIDF9Ae0TQNaJAgMBAAE="
    const val GIVE_UP_MS = 20 * 60 * 60 * 1000L
    /** Sent again if no worker has taken it by then (the worker may have been between shifts). */
    const val RESEND_MS = 25 * 60 * 1000L

    data class Job(val projectId: String, val jobId: String, val key: String, val sentAt: Long, val posted: Long,
                   val state: String, val step: String = "") {
        fun json(): JSONObject = JSONObject().put("p", projectId).put("j", jobId).put("k", key).put("s", sentAt)
            .put("posted", posted).put("state", state).put("step", step)
        companion object {
            fun from(o: JSONObject) = Job(o.getString("p"), o.getString("j"), o.getString("k"), o.optLong("s"),
                o.optLong("posted"), o.optString("state", "unsent"), o.optString("step"))
        }
    }

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS).build()
    }
    private val rnd = SecureRandom()

    // ---- the jobs in flight (on the phone only) ----
    fun jobs(context: Context): List<Job> = runCatching {
        val a = JSONArray(app(context).settings.freeCloudJobs)
        (0 until a.length()).map { Job.from(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized private fun save(context: Context, list: List<Job>) {
        app(context).settings.freeCloudJobs = JSONArray(list.map { it.json() }).toString()
    }
    @Synchronized private fun update(context: Context, j: Job) = save(context, jobs(context).filter { it.jobId != j.jobId } + j)
    @Synchronized private fun drop(context: Context, j: Job) {
        save(context, jobs(context).filter { it.jobId != j.jobId })
        envelopeFile(context, j.jobId).delete()
    }
    private fun envelopeFile(context: Context, jobId: String) = File(context.filesDir, "freecloud/$jobId.json")
    private fun app(context: Context) = context.applicationContext as App

    fun active(context: Context) = jobs(context).isNotEmpty()

    /** The app version the cloud worker builds, read from its branch at most once an hour. */
    internal const val WORKER_VERSION_URL = "https://raw.githubusercontent.com/Josim-999/NMSD.A/ccr-48b99180-tgx8af/android/app/build.gradle.kts"
    @Volatile private var cloudVersion = 0L to false
    private fun cloudSpeaksBangla(): Boolean {
        if (System.currentTimeMillis() - cloudVersion.first < 3_600_000) return cloudVersion.second
        val ok = runCatching {
            http.newCall(Request.Builder().url(WORKER_VERSION_URL).build()).execute().use { r -> r.isSuccessful && speaksBangla(r.body?.string().orEmpty()) }
        }.getOrDefault(false)
        cloudVersion = System.currentTimeMillis() to ok
        return ok
    }
    internal fun speaksBangla(gradle: String): Boolean {
        val v = Regex("versionName\\s*=\\s*\"(\\d+)\\.(\\d+)").find(gradle) ?: return false
        return v.groupValues[1].toInt() * 1000 + v.groupValues[2].toInt() >= 3058
    }

    // ---- sending ----
    /** Sends this video to the free cloud (once per video); never slows down or fails the phone's own job. */
    fun submitInBackground(context: Context, projectId: String) {
        val a = app(context)
        if (!a.settings.freeCloudOn) return
        if (jobs(context).any { it.projectId == projectId && System.currentTimeMillis() - it.sentAt < GIVE_UP_MS }) return
        thread(name = "free-cloud-send") {
            // 3.58: the cloud runs the app version of its own branch; one older than 3.58 has no Bangla letters or rules.
            if (a.store.get(projectId)?.let { com.videostudio.app.ai.Bangla.isOn(it) } == true && !cloudSpeaksBangla()) {
                a.settings.freeCloudLast = "Free cloud: Bangla videos are made on this phone until the cloud has version 3.58."
                return@thread
            }
            runCatching { submit(context, projectId) }.onFailure { a.settings.freeCloudLast = "Free cloud: ${it.message?.take(120)}" }
        }
    }

    @Synchronized
    fun submit(context: Context, projectId: String): Job? {
        val a = app(context)
        if (jobs(context).any { it.projectId == projectId && System.currentTimeMillis() - it.sentAt < GIVE_UP_MS }) return null
        val p = a.store.get(projectId) ?: return null
        val key = ByteArray(32).also { rnd.nextBytes(it) }
        val jobId = ByteArray(10).also { rnd.nextBytes(it) }.joinToString("") { "%02x".format(it) }
        val payload = JSONObject().put("project", p.toJson()).put("settings", CloudSettings.export(context)).put("sent", System.currentTimeMillis())
        val env = envelope(jobId, key, payload.toString().toByteArray())
        envelopeFile(context, jobId).apply { parentFile?.mkdirs(); writeText(env) }
        val job = Job(projectId, jobId, b64(key), System.currentTimeMillis(), 0L, "unsent")
        update(context, job)
        runCatching { com.videostudio.app.work.BackgroundJob.scheduleWatch(context) }
        runCatching { com.videostudio.app.work.BackgroundJob.scheduleOnline(context) }
        return post(context, job)
    }

    private fun post(context: Context, job: Job): Job {
        val env = envelopeFile(context, job.jobId).takeIf { it.exists() }?.readText() ?: return job
        val r = Request.Builder().url("$ntfy/$QUEUE").post(env.toRequestBody("text/plain".toMediaType()))
            .header("User-Agent", "videostudio").build()
        http.newCall(r).execute().use { if (!it.isSuccessful) throw IllegalStateException("relay answered ${it.code}") }
        val sent = job.copy(posted = System.currentTimeMillis(), state = if (job.state == "unsent") "sent" else job.state)
        update(context, sent)
        app(context).settings.freeCloudLast = "Free cloud: \"${app(context).store.get(job.projectId)?.displayTitle()?.take(50) ?: "video"}\" sent; it is made even if this phone goes offline."
        return sent
    }

    /** The encrypted job, exactly as the worker opens it: {v, id, w = RSA-OAEP(key), b = box(key, gzip(payload))}. */
    fun envelope(jobId: String, key: ByteArray, payload: ByteArray): String {
        val pub = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(PUBLIC_KEY)))
        val rsa = Cipher.getInstance("RSA/ECB/OAEPPadding")
        // SHA-256 for both the hash and MGF1 (Android's default MGF1 is SHA-1, which the key opener would refuse).
        rsa.init(Cipher.ENCRYPT_MODE, pub, OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT))
        val gz = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(payload) } }.toByteArray()
        return JSONObject().put("v", 1).put("id", jobId).put("w", b64(rsa.doFinal(key))).put("b", b64(box(key, gz))).toString()
    }

    // ---- the "VSB1" box (same as the worker): AES-256-CTR + HMAC-SHA256 over everything before the tag ----
    private fun keys(k: ByteArray): Pair<ByteArray, ByteArray> {
        fun h(label: String) = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(k, "HmacSHA256")) }.doFinal(label.toByteArray())
        return h("vs-enc") to h("vs-mac")
    }

    fun box(k: ByteArray, plain: ByteArray): ByteArray {
        val (ek, mk) = keys(k)
        val iv = ByteArray(16).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/CTR/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(ek, "AES"), IvParameterSpec(iv)) }
        val body = "VSB1".toByteArray() + iv + c.doFinal(plain)
        return body + Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(mk, "HmacSHA256")) }.doFinal(body)
    }

    fun unbox(k: ByteArray, data: ByteArray): ByteArray {
        val (ek, mk) = keys(k)
        require(data.size >= 52 && String(data, 0, 4) == "VSB1") { "not a cloud box" }
        val body = data.copyOfRange(0, data.size - 32)
        val tag = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(mk, "HmacSHA256")) }.doFinal(body)
        require(MessageDigest.isEqual(tag, data.copyOfRange(data.size - 32, data.size))) { "the cloud box was changed" }
        val c = Cipher.getInstance("AES/CTR/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(ek, "AES"), IvParameterSpec(body.copyOfRange(4, 20))) }
        return c.doFinal(body, 20, body.size - 20)
    }

    /** Opens a big box file without loading it: checks the tag first, then decrypts as a stream. */
    fun openFile(k: ByteArray, f: File): InputStream {
        val (ek, mk) = keys(k)
        val len = f.length()
        require(len >= 52) { "the cloud result is too short" }
        val mac = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(mk, "HmacSHA256")) }
        val head = ByteArray(20)
        RandomAccessFile(f, "r").use { raf ->
            raf.readFully(head)
            require(String(head, 0, 4) == "VSB1") { "not a cloud box" }
            mac.update(head)
            val buf = ByteArray(1 shl 16)
            var left = len - 32 - 20
            while (left > 0) { val n = raf.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n < 0) break; mac.update(buf, 0, n); left -= n }
            val tag = ByteArray(32); raf.seek(len - 32); raf.readFully(tag)
            require(MessageDigest.isEqual(mac.doFinal(), tag)) { "the cloud result was changed" }
        }
        val c = Cipher.getInstance("AES/CTR/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(ek, "AES"), IvParameterSpec(head.copyOfRange(4, 20))) }
        val raw = f.inputStream().also { it.skip(20) }
        val limited = object : java.io.FilterInputStream(raw) {
            var left = len - 32 - 20
            override fun read(): Int = if (left <= 0) -1 else super.read().also { if (it >= 0) left-- }
            override fun read(b: ByteArray, off: Int, n: Int): Int {
                if (left <= 0) return -1
                val r = super.read(b, off, minOf(n.toLong(), left).toInt()); if (r > 0) left -= r; return r
            }
        }
        return CipherInputStream(limited, c)
    }

    fun statusTopic(jobId: String, key: ByteArray): String =
        "vs-s-" + MessageDigest.getInstance("SHA-256").digest(jobId.toByteArray() + key).joinToString("") { "%02x".format(it) }.take(24)

    /** The worker's latest word on a job (taken / working / done / failed), newest last. */
    fun statuses(jobId: String, key: ByteArray): List<JSONObject> {
        val r = Request.Builder().url("$ntfy/${statusTopic(jobId, key)}/json?poll=1&since=all").header("User-Agent", "videostudio").build()
        val text = http.newCall(r).execute().use { if (it.isSuccessful) it.body?.string().orEmpty() else "" }
        return text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
            runCatching {
                val m = JSONObject(line)
                if (m.optString("event") != "message") null
                else JSONObject(String(unbox(key, Base64.getDecoder().decode(m.getString("message").trim()))))
            }.getOrNull()
        }
    }

    private fun sendStatus(jobId: String, key: ByteArray, state: String) = runCatching {
        val body = Base64.getEncoder().encodeToString(box(key, JSONObject().put("state", state).put("t", System.currentTimeMillis() / 1000).toString().toByteArray()))
        http.newCall(Request.Builder().url("$ntfy/${statusTopic(jobId, key)}").post(body.toRequestBody("text/plain".toMediaType())).build()).execute().close()
    }

    // ---- bringing videos home ----
    fun tickInBackground(context: Context) {
        if (!active(context)) return
        thread(name = "free-cloud-check") { runCatching { tick(context) } }
    }

    /** Sends what could not be sent yet, follows the worker's progress, and brings finished videos home. Returns how many came home. */
    @Synchronized
    fun tick(context: Context): Int {
        val a = app(context)
        var home = 0
        for (job in jobs(context)) {
            val now = System.currentTimeMillis()
            val p = a.store.get(job.projectId)
            if (p == null || now - job.sentAt > GIVE_UP_MS) { drop(context, job); continue }
            val key = Base64.getDecoder().decode(job.key)
            if (CloudMake.phoneFinished(a, p, job.sentAt)) {
                // The phone was first: the cloud can stop working on it.
                sendStatus(job.jobId, key, "cancel"); drop(context, job); continue
            }
            var j = job
            if (j.state == "unsent" || (j.state == "sent" && now - j.posted > RESEND_MS)) j = runCatching { post(context, j) }.getOrDefault(j)
            if (j.state == "unsent") continue
            val st = runCatching { statuses(j.jobId, key) }.getOrDefault(emptyList()).lastOrNull()
            val state = st?.optString("state").orEmpty()
            if (st != null && state !in setOf("", "cancel")) {
                j = j.copy(state = if (state == "working") "taken" else state, step = st.optString("step").take(160))
                update(context, j)
                if (state == "taken" || state == "working") a.settings.freeCloudLast = "Free cloud: ${p.displayTitle().take(40)}: ${j.step}"
            }
            if (state == "failed") {
                a.settings.freeCloudLast = "Free cloud could not make \"${p.displayTitle().take(40)}\" (${j.step.take(100)}); the phone makes it."
                drop(context, j); continue
            }
            if (state == "done" || j.state == "done" || (j.state == "taken" && now - j.posted > 15 * 60_000L)) {
                if (bringHome(context, j, p, key)) { home++; drop(context, j) }
            }
        }
        return home
    }

    private fun bringHome(context: Context, job: Job, p: Project, key: ByteArray): Boolean {
        val a = app(context)
        val dir = p.dir(a.store.root).apply { mkdirs() }
        val f = File(dir, "cloud_result.bin")
        val r = Request.Builder().url("$results/cj-${job.jobId}/result.bin").header("User-Agent", "videostudio").build()
        val got = runCatching {
            http.newCall(r).execute().use { res ->
                if (!res.isSuccessful) return@use false
                res.body!!.byteStream().use { input -> f.outputStream().use { input.copyTo(it) } }
                true
            }
        }.getOrDefault(false)
        if (!got) return false
        return runCatching {
            var video: File? = null; var proj: File? = null
            ZipInputStream(openFile(key, f)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val out = when (e.name) {
                        "video.mp4" -> File(dir, "video.cloud.mp4").also { video = it }
                        "project.json" -> File(dir, "project.cloud.json").also { proj = it }
                        "credits.txt" -> File(dir, "credits.txt")
                        else -> null
                    } ?: continue
                    out.outputStream().use { z.copyTo(it) }
                }
            }
            f.delete()
            val v = video ?: throw IllegalStateException("no video in the cloud result")
            if (CloudMake.phoneFinished(a, p, job.sentAt)) { v.delete(); proj?.delete(); return@runCatching }
            CloudMake.useCloudVideo(context, p, v, proj)
            a.settings.freeCloudLast = "Free cloud: \"${p.displayTitle().take(50)}\" is ready (made while the phone was away)."
        }.onFailure { f.delete(); a.settings.freeCloudLast = "Free cloud: ${it.message?.take(120)}" }.isSuccess
    }

    private fun b64(b: ByteArray) = Base64.getEncoder().encodeToString(b)
}
