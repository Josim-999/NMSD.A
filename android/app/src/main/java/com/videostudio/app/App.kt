package com.videostudio.app

import android.app.Application
import com.videostudio.app.data.Migrations
import com.videostudio.app.data.ProjectStore
import com.videostudio.app.data.Settings
import com.videostudio.app.upload.PostAll
import com.videostudio.app.work.Jobs
import java.io.File

class App : Application() {
    lateinit var settings: Settings
    lateinit var store: ProjectStore
    lateinit var jobs: Jobs
    lateinit var postAll: PostAll

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        store = ProjectStore(File(filesDir, "projects"))
        Migrations.run(this, store)
        jobs = Jobs(this, store, settings)
        postAll = PostAll(store)
        // 3.32: knows whether the app is on screen (for "finished" notifications and the one-time battery question).
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(a: android.app.Activity) { started++; visible = started > 0 }
            override fun onActivityStopped(a: android.app.Activity) { started = (started - 1).coerceAtLeast(0); visible = started > 0 }
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) {}
            override fun onActivityResumed(a: android.app.Activity) {}
            override fun onActivityPaused(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
        // 3.32: whatever woke the app (the owner opening it, the watchdog, the sticky service), jobs that Android cut
        // off are started again right away, so every video finishes by itself.
        runCatching { jobs.resumePending() }
        runCatching { com.videostudio.app.cloud.CloudMake.collectInBackground(this) }
        if (settings.cloudJobs.isNotEmpty()) runCatching { com.videostudio.app.work.BackgroundJob.scheduleWatch(this) }
    }

    private var started = 0

    companion object {
        @Volatile var visible = false
    }
}
