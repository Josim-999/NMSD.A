package com.videostudio.app.cloud

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.videostudio.app.App
import com.videostudio.app.data.Project
import com.videostudio.app.data.Status
import com.videostudio.app.work.Jobs
import org.json.JSONObject
import java.io.File
import kotlin.concurrent.thread

/**
 * 3.32: the cloud side. Runs only on the free virtual phone in GitHub Actions, started by adb (it needs the DUMP
 * permission, which only adb and the system have, so no app on a real phone can start it). Reads the job and the
 * settings the runner pushed, makes the video with the normal pipeline and leaves out.mp4 for the runner.
 */
class CloudRunActivity : ComponentActivity() {
    private var status by mutableStateOf("Video Studio cloud")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val dir = getExternalFilesDir("cloud")!!.apply { mkdirs() }
        setContent { Column(Modifier.padding(24.dp)) { Text(status) } }
        if (intent.getBooleanExtra("prepare", false) || intent.getStringExtra("job") == null) { finish(); return }
        thread(name = "cloud-run") { run(dir) }
    }

    private fun run(dir: File) {
        val app = application as App
        fun fail(msg: String) { File(dir, "error.txt").writeText(msg); status = "Failed: $msg" }
        try {
            File(dir, "settings.json").takeIf { it.exists() }?.let { f ->
                CloudSettings.import(this, JSONObject(f.readText().ifBlank { "{}" })); f.delete()
            }
            val job = JSONObject(File(dir, "job.json").readText())
            val p = Project.fromJson(job.getJSONObject("project"))
            p.error = ""
            p.status = if (p.scenes.isEmpty()) Status.NEW else Status.SCRIPTED
            app.store.save(p)
            if (p.scenes.isEmpty()) app.jobs.run(p.id, Jobs.KIND_SCRIPT, Jobs.AUTO) else app.jobs.run(p.id, Jobs.KIND_RENDER)
            while (true) {
                Thread.sleep(2000)
                val st = app.jobs.state.value[p.id] ?: continue
                status = "${p.displayTitle()}\n${st.step} ${st.progress?.let { (it * 100).toInt().toString() + "%" } ?: ""}"
                File(dir, "progress.txt").appendText(status.replace('\n', ' ') + "\n")
                if (!st.running) {
                    val done = app.store.get(p.id) ?: p
                    val video = done.video(app.store.root)
                    if (st.error == null && video.exists() && video.length() > 0) {
                        video.copyTo(File(dir, "out.mp4"), true)
                        File(dir, "out.json").writeText(done.toJson().toString())
                        File(done.dir(app.store.root), "credits.txt").takeIf { it.exists() }?.copyTo(File(dir, "out_credits.txt"), true)
                        File(dir, "done.txt").writeText("ok")
                        status = "Done: ${done.displayTitle()}"
                    } else fail(st.error ?: done.error.ifBlank { "No video was made." })
                    break
                }
            }
        } catch (t: Throwable) {
            fail(t.message ?: t.toString())
        }
    }
}
