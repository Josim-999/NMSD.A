package com.videostudio.app.cloud

import android.content.Context
import android.content.SharedPreferences
import com.videostudio.app.BuildConfig
import com.videostudio.app.data.Project
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Settings
import com.videostudio.app.data.Status
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * 3.32 (owner: "the video must finish even if I close the app; use any free server, even my GitHub"):
 * every video is also made in the cloud, for free, on GitHub Actions in the owner's own repository
 * (public repositories get unlimited free minutes on 4-CPU machines with hardware-accelerated Android emulators).
 * The cloud runs THIS app (the same APK, uploaded once per version) on a virtual Android phone, so the video is
 * exactly what the phone would make. Whichever finishes first wins: if the phone was stopped, the finished video
 * comes back from the cloud by itself (the watchdog checks every few minutes, and on every app start).
 *
 * Keys travel only as an encrypted GitHub Actions secret (sealed box), never in the repository or the logs.
 * Social sign-ins (YouTube, Buffer, Upload-Post) are never sent: posting stays on the phone.
 */
class GitHub(private val token: String, private val api: String = CloudMake.apiBase) {
    class Error(message: String) : Exception(message)

    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(300, TimeUnit.SECONDS).writeTimeout(300, TimeUnit.SECONDS).build()

    private fun req(url: String) = Request.Builder().url(if (url.startsWith("http")) url else api + url)
        .header("Authorization", "Bearer ${token.trim()}")
        .header("Accept", "application/vnd.github+json")
        .header("X-GitHub-Api-Version", "2022-11-28")

    /** Returns (code, body). Throws a readable error on a bad token or the hourly limit. */
    fun call(method: String, path: String, body: JSONObject? = null): Pair<Int, String> {
        val rb = body?.toString()?.toRequestBody("application/json".toMediaType())
        val r = req(path).method(method, rb ?: if (method == "PUT" || method == "POST" || method == "PATCH") ByteArray(0).toRequestBody(null) else null).build()
        http.newCall(r).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (res.code == 401) throw Error("GitHub refused the token. Make a new one (Settings → Cloud → Get my GitHub token) and paste it again.")
            if (res.code == 403 && text.contains("rate limit", true)) throw Error("GitHub's hourly limit is reached; the cloud tries again by itself.")
            return res.code to text
        }
    }

    fun json(method: String, path: String, body: JSONObject? = null, ok: Set<Int> = setOf(200, 201)): JSONObject {
        val (code, text) = call(method, path, body)
        if (code !in ok) throw Error("GitHub $method ${path.substringBefore('?')}: $code ${JSONObject(text.ifBlank { "{}" }).optString("message").take(160)}")
        return if (text.isBlank()) JSONObject() else JSONObject(text)
    }

    fun login(): String = json("GET", "/user").getString("login")

    /** The cloud repository: created once (public, so GitHub's free minutes are unlimited). Returns its default branch. */
    fun ensureRepo(owner: String, name: String): String {
        val (code, text) = call("GET", "/repos/$owner/$name")
        if (code == 200) return JSONObject(text).optString("default_branch", "main")
        json("POST", "/user/repos", JSONObject().put("name", name).put("private", false).put("auto_init", true)
            .put("description", "Video Studio cloud: makes my videos on a free virtual phone when my phone stops the app."))
        repeat(10) { if (call("GET", "/repos/$owner/$name/branches/main").first == 200) return "main"; Thread.sleep(1500) }
        return "main"
    }

    fun putFile(repo: String, path: String, content: ByteArray, message: String, branch: String) {
        val (code, text) = call("GET", "/repos/$repo/contents/$path?ref=$branch")
        val sha = if (code == 200) JSONObject(text).optString("sha") else ""
        val existing = if (code == 200) JSONObject(text).optString("content").replace("\n", "") else ""
        val b64 = android.util.Base64.encodeToString(content, android.util.Base64.NO_WRAP)
        if (existing == b64) return
        json("PUT", "/repos/$repo/contents/$path", JSONObject().put("message", message).put("content", b64).put("branch", branch)
            .apply { if (sha.isNotBlank()) put("sha", sha) })
    }

    fun deleteFile(repo: String, path: String, branch: String) {
        val (code, text) = call("GET", "/repos/$repo/contents/$path?ref=$branch")
        if (code != 200) return
        call("DELETE", "/repos/$repo/contents/$path", JSONObject().put("message", "done").put("sha", JSONObject(text).getString("sha")).put("branch", branch))
    }

    /** Stores an Actions secret, encrypted on the phone with the repository's public key (libsodium sealed box). */
    fun putSecret(repo: String, name: String, value: String) {
        val key = json("GET", "/repos/$repo/actions/secrets/public-key")
        val pk = android.util.Base64.decode(key.getString("key"), android.util.Base64.DEFAULT)
        val sealed = SealedBox.seal(value.toByteArray(), pk)
        json("PUT", "/repos/$repo/actions/secrets/$name", JSONObject()
            .put("encrypted_value", android.util.Base64.encodeToString(sealed, android.util.Base64.NO_WRAP))
            .put("key_id", key.getString("key_id")), ok = setOf(201, 204))
    }

    fun release(repo: String, tag: String): JSONObject? {
        val (code, text) = call("GET", "/repos/$repo/releases/tags/$tag")
        return if (code == 200) JSONObject(text) else null
    }

    fun createRelease(repo: String, tag: String, branch: String): JSONObject =
        json("POST", "/repos/$repo/releases", JSONObject().put("tag_name", tag).put("name", tag).put("target_commitish", branch)
            .put("body", "Video Studio app used by the cloud."))

    fun uploadAsset(uploadUrl: String, name: String, file: File, type: String) {
        val url = uploadUrl.substringBefore("{") + "?name=$name"
        http.newCall(req(url).post(file.asRequestBody(type.toMediaType())).build()).execute().use {
            if (it.code !in setOf(200, 201)) throw Error("GitHub upload of $name: ${it.code}")
        }
    }

    fun download(repo: String, assetId: Long, to: File) {
        // GitHub answers with a redirect to its file store; OkHttp drops the token on the other host by itself.
        http.newCall(req("/repos/$repo/releases/assets/$assetId").header("Accept", "application/octet-stream").build()).execute().use { r ->
            if (!r.isSuccessful) throw Error("Download from the cloud failed: ${r.code}")
            to.parentFile?.mkdirs()
            r.body!!.byteStream().use { input -> to.outputStream().use { input.copyTo(it) } }
        }
    }

    fun dispatch(repo: String, workflow: String, branch: String, inputs: JSONObject) {
        // Right after the workflow file is written GitHub can need a few seconds to know it.
        var last = 0
        repeat(6) {
            last = call("POST", "/repos/$repo/actions/workflows/$workflow/dispatches", JSONObject().put("ref", branch).put("inputs", inputs)).first
            if (last == 204) return
            Thread.sleep(4000)
        }
        throw Error("GitHub did not start the cloud job ($last).")
    }

    companion object { const val API = "https://api.github.com" }
}

/** Which settings the cloud phone needs (AI, voice, picture keys and style), and never social sign-ins. */
object CloudSettings {
    private val SKIP = listOf("yt_", "autopost", "buffer_", "connected_accounts", "post_targets", "used_topics", "cloud_",
        "ig_", "fb_page", "tiktok_name", "asked_battery", "gpu_")

    fun shared(context: Context): SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun export(context: Context): JSONObject {
        val o = JSONObject()
        for ((k, v) in shared(context).all) {
            if (SKIP.any { k.startsWith(it) } || v == null) continue
            when (v) {
                is String -> if (v.length <= 6000) o.put(k, JSONObject().put("t", "s").put("v", v))
                is Boolean -> o.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> o.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> o.put(k, JSONObject().put("t", "l").put("v", v))
                is Float -> o.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                is Set<*> -> o.put(k, JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() })))
            }
        }
        return o
    }

    fun import(context: Context, o: JSONObject) {
        val e = shared(context).edit()
        for (k in o.keys()) {
            if (SKIP.any { k.startsWith(it) }) continue
            val x = o.getJSONObject(k)
            when (x.optString("t")) {
                "s" -> e.putString(k, x.getString("v"))
                "b" -> e.putBoolean(k, x.getBoolean("v"))
                "i" -> e.putInt(k, x.getInt("v"))
                "l" -> e.putLong(k, x.getLong("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "set" -> e.putStringSet(k, x.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
            }
        }
        // The cloud phone never asks questions, never sends to the cloud itself and renders on the processor.
        e.putBoolean("asked_battery", true).putBoolean("cloud_on", false).putBoolean("cloud_free_on", false).putString("gpu_render", "false")
        e.commit()
    }
}

object CloudMake {
    /** GitHub's API (tests point this at a local fake). */
    @Volatile var apiBase = GitHub.API
    const val REPO = "videostudio-cloud"
    const val WORKFLOW = "make.yml"
    const val SECRET = "VS_SETTINGS"
    const val TOKEN_PAGE = "https://github.com/settings/tokens/new?scopes=repo,workflow&description=Video%20Studio%20cloud"
    const val GIVE_UP_MS = 4 * 60 * 60 * 1000L

    fun ready(s: Settings) = s.cloudOn && s.cloudToken.isNotBlank() && s.cloudRepo.contains('/')

    /** One-time setup: the free cloud repository with its workflow. Returns "owner/repo". */
    fun setup(s: Settings, token: String): String {
        val gh = GitHub(token)
        val login = gh.login()
        val branch = gh.ensureRepo(login, REPO)
        val repo = "$login/$REPO"
        gh.putFile(repo, ".github/workflows/$WORKFLOW", WORKFLOW_YML.toByteArray(), "Video Studio cloud workflow", branch)
        gh.putFile(repo, ".github/make.sh", MAKE_SH.toByteArray(), "Video Studio cloud script", branch)
        s.cloudToken = token.trim(); s.cloudRepo = repo; s.cloudBranch = branch; s.cloudOn = true
        return repo
    }

    /** Starts the cloud copy of a video in the background (never slows the phone, never fails its job). */
    fun sendInBackground(context: Context, s: Settings, store: ProjectStore, projectId: String) {
        if (!ready(s)) return
        if (s.cloudJobs.any { it.projectId == projectId && System.currentTimeMillis() - it.sentAt < GIVE_UP_MS }) return
        thread(name = "cloud-send") { runCatching { send(context, s, store, projectId) }.onFailure { s.cloudLast = "Cloud: ${it.message?.take(160)}" } }
    }

    fun send(context: Context, s: Settings, store: ProjectStore, projectId: String): String {
        val p = store.get(projectId) ?: return ""
        val gh = GitHub(s.cloudToken)
        val repo = s.cloudRepo; val branch = s.cloudBranch.ifBlank { "main" }
        val apkTag = "app-${BuildConfig.VERSION_NAME}-${BuildConfig.VERSION_CODE}"
        // The same app as on the phone, uploaded once per version.
        val rel = gh.release(repo, apkTag) ?: gh.createRelease(repo, apkTag, branch)
        val assets = rel.optJSONArray("assets") ?: JSONArray()
        if ((0 until assets.length()).none { assets.getJSONObject(it).optString("name") == "app.apk" })
            gh.uploadAsset(rel.getString("upload_url"), "app.apk", File(context.applicationInfo.sourceDir), "application/vnd.android.package-archive")
        gh.putSecret(repo, SECRET, CloudSettings.export(context).toString())
        val jobId = jobId(projectId)
        val payload = JSONObject().put("project", p.toJson()).put("sent", System.currentTimeMillis())
        gh.putFile(repo, "jobs/$jobId.json", payload.toString().toByteArray(), "Make: ${p.displayTitle().take(60)}", branch)
        gh.dispatch(repo, WORKFLOW, branch, JSONObject().put("job", jobId).put("apk", apkTag))
        s.addCloudJob(Settings.CloudJob(projectId, jobId, System.currentTimeMillis()))
        s.cloudLast = "Cloud: making \"${p.displayTitle().take(50)}\" on a free virtual phone (github.com/$repo/actions)."
        return jobId
    }

    fun jobId(projectId: String) = projectId.filter { it.isLetterOrDigit() || it == '-' }.take(40).trim('-') + "-" + (System.currentTimeMillis() / 1000)

    /**
     * Brings finished cloud videos home. Called by the watchdog, on every app start and from the screen.
     * If the phone has not finished that video yet, the cloud one is used (and the phone's own attempt is stopped);
     * if the phone already finished, the cloud copy is just cleaned up. Returns how many videos came home.
     */
    @Synchronized
    fun collect(context: Context): Int {
        val app = context.applicationContext as com.videostudio.app.App
        val s = app.settings
        if (s.cloudToken.isBlank() || s.cloudJobs.isEmpty()) return 0
        val gh = GitHub(s.cloudToken)
        val repo = s.cloudRepo; val branch = s.cloudBranch.ifBlank { "main" }
        var home = 0
        for (job in s.cloudJobs) {
            val rel = runCatching { gh.release(repo, "job-${job.jobId}") }.getOrNull()
            if (rel == null) {
                if (System.currentTimeMillis() - job.sentAt > GIVE_UP_MS) s.removeCloudJob(job.jobId)
                continue
            }
            val assets = rel.optJSONArray("assets") ?: JSONArray()
            val byName = (0 until assets.length()).associate { assets.getJSONObject(it).let { a -> a.getString("name") to a.getLong("id") } }
            val p = app.store.get(job.projectId)
            if (p != null && "video.mp4" in byName && !phoneFinished(app, p, job.sentAt)) {
                val ok = runCatching {
                    val dir = p.dir(app.store.root)
                    val tmp = File(dir, "video.cloud.mp4")
                    gh.download(repo, byName.getValue("video.mp4"), tmp)
                    val cloudProject = byName["project.json"]?.let { id -> File(dir, "project.cloud.json").also { gh.download(repo, id, it) } }
                    byName["credits.txt"]?.let { id -> gh.download(repo, id, File(dir, "credits.txt")) }
                    useCloudVideo(context, p, tmp, cloudProject)
                    home++
                }.onFailure { s.cloudLast = "Cloud: ${it.message?.take(160)}" }.isSuccess
                if (!ok) continue // try again at the next check
            } else if (p != null && "error.txt" in byName && !phoneFinished(app, p, job.sentAt) && !app.jobs.isRunning(p.id)) {
                val f = File(context.cacheDir, "cloud-error.txt")
                runCatching { gh.download(repo, byName.getValue("error.txt"), f); p.error = "Cloud: " + f.readText().take(300); app.store.save(p) }
            }
            // Clean up: the release, its tag and the job file.
            runCatching { gh.call("DELETE", "/repos/$repo/releases/${rel.getLong("id")}") }
            runCatching { gh.call("DELETE", "/repos/$repo/git/refs/tags/job-${job.jobId}") }
            runCatching { gh.deleteFile(repo, "jobs/${job.jobId}.json", branch) }
            s.removeCloudJob(job.jobId)
        }
        return home
    }

    /**
     * Puts a video made in the cloud in place of the phone's (3.32, shared with the 3.35 free cloud): the phone's own
     * attempt is stopped first so it cannot overwrite it, the cloud's script/credits are kept, and the owner is told.
     */
    fun useCloudVideo(context: Context, p: Project, tmp: File, cloudProject: File?) {
        val app = context.applicationContext as com.videostudio.app.App
        if (app.jobs.isRunning(p.id)) {
            app.jobs.cancel(p.id)
            val until = System.currentTimeMillis() + 90_000
            while (app.jobs.isRunning(p.id) && System.currentTimeMillis() < until) Thread.sleep(500)
        }
        app.jobs.pending.remove(p.id)
        val video = p.video(app.store.root)
        video.parentFile?.mkdirs()
        video.delete(); if (!tmp.renameTo(video)) { tmp.copyTo(video, true); tmp.delete() }
        val merged = cloudProject?.let { f -> runCatching { Project.fromJson(JSONObject(f.readText())) }.getOrNull().also { f.delete() } } ?: p
        val now = app.store.get(p.id) ?: p
        merged.uploads = now.uploads
        merged.status = if (now.status == Status.POSTED) Status.POSTED else Status.RENDERED
        merged.error = ""
        app.store.save(merged)
        com.videostudio.app.work.BackgroundJob.notify(context, p.id, "Video ready: ${merged.displayTitle()}", "Made in the free cloud while the phone was away. Tap to open.")
    }

    fun phoneFinished(app: com.videostudio.app.App, p: Project, sentAt: Long): Boolean {
        val v = p.video(app.store.root)
        return !app.jobs.isRunning(p.id) && app.jobs.pending.get(p.id) == null && v.exists() && v.lastModified() > sentAt &&
            (p.status == Status.RENDERED || p.status == Status.POSTED)
    }

    fun collectInBackground(context: Context) {
        val s = (context.applicationContext as com.videostudio.app.App).settings
        if (s.cloudJobs.isEmpty()) return
        thread(name = "cloud-collect") { runCatching { collect(context) } }
    }

    // ---- What runs in the cloud ----
    val WORKFLOW_YML = """
name: Make video
run-name: make ${'$'}{{ inputs.job }}
on:
  workflow_dispatch:
    inputs:
      job:
        description: Job id (jobs/<id>.json)
        required: true
      apk:
        description: Release tag that holds the app
        required: true
permissions:
  contents: write
concurrency:
  group: make-${'$'}{{ inputs.job }}
jobs:
  make:
    runs-on: ubuntu-latest
    timeout-minutes: 150
    steps:
      - uses: actions/checkout@v5
      - name: Hardware acceleration for the virtual phone
        run: |
          echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm4all.rules
          sudo udevadm control --reload-rules
          sudo udevadm trigger --name-match=kvm
      - name: Get the app
        env:
          GH_TOKEN: ${'$'}{{ github.token }}
        run: gh release download "${'$'}{{ inputs.apk }}" -p app.apk -O app.apk
      - name: Settings (encrypted secret, never printed)
        env:
          VS_SETTINGS: ${'$'}{{ secrets.VS_SETTINGS }}
        run: printf '%s' "${'$'}VS_SETTINGS" > settings.json
      - name: Make the video on a virtual Android phone
        uses: reactivecircus/android-emulator-runner@v2
        with:
          api-level: 34
          target: google_apis
          arch: x86_64
          ram-size: 4096M
          disk-size: 8G
          emulator-options: -no-window -gpu swiftshader_indirect -no-snapshot -noaudio -no-boot-anim
          disable-animations: true
          script: bash .github/make.sh "${'$'}{{ inputs.job }}"
      - name: Send the video back to the phone
        if: always()
        env:
          GH_TOKEN: ${'$'}{{ github.token }}
        run: |
          rm -f settings.json
          mkdir -p out
          [ -f out/video.mp4 ] || [ -f out/error.txt ] || echo "The virtual phone stopped before the video was made." > out/error.txt
          gh release create "job-${'$'}{{ inputs.job }}" out/* --title "job ${'$'}{{ inputs.job }}" --notes "Made by Video Studio cloud" --target "${'$'}{{ github.ref_name }}"
""".trimStart()

    val MAKE_SH = """
#!/bin/bash
# Runs inside the GitHub runner while the virtual phone is up. Never prints settings.
JOB="${'$'}1"
PKG=com.videostudio.app
D=/sdcard/Android/data/${'$'}PKG/files/cloud
mkdir -p out
adb install -r -g app.apk || { echo "Could not install the app" > out/error.txt; exit 0; }
adb shell am start -W -n ${'$'}PKG/.cloud.CloudRunActivity --ez prepare true
sleep 4
adb shell mkdir -p ${'$'}D
adb push "jobs/${'$'}JOB.json" ${'$'}D/job.json
adb push settings.json ${'$'}D/settings.json >/dev/null
rm -f settings.json
adb shell am start -n ${'$'}PKG/.cloud.CloudRunActivity --es job "${'$'}JOB"
for i in ${'$'}(seq 1 720); do
  sleep 10
  if adb shell "[ -f ${'$'}D/done.txt ] || [ -f ${'$'}D/error.txt ] && echo end" | grep -q end; then break; fi
  if [ ${'$'}((i % 6)) -eq 0 ]; then adb shell cat ${'$'}D/progress.txt 2>/dev/null | tail -1; adb shell input keyevent KEYCODE_WAKEUP; fi
done
adb pull ${'$'}D/out.mp4 out/video.mp4 || true
adb pull ${'$'}D/out.json out/project.json || true
adb pull ${'$'}D/out_credits.txt out/credits.txt || true
adb pull ${'$'}D/error.txt out/error.txt || true
adb pull ${'$'}D/progress.txt out/progress.txt || true
adb shell rm -f ${'$'}D/settings.json
ls -la out
""".trimStart()
}
