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
            override fun onActivityStarted(a: android.app.Activity) {
                started++; visible = started > 0
                // 3.33: opening the app finishes right away whatever can be finished now (waiting jobs go first).
                if (started == 1) runCatching { jobs.resumePending(force = true) }
            }
            override fun onActivityStopped(a: android.app.Activity) { started = (started - 1).coerceAtLeast(0); visible = started > 0 }
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) {}
            override fun onActivityResumed(a: android.app.Activity) {}
            override fun onActivityPaused(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
        // 3.32: whatever woke the app (the owner opening it, the watchdog, the sticky service), jobs that Android cut
        // off are started again right away, so every video finishes by itself.
        runCatching { com.videostudio.app.data.BundledKeys.apply(this) } // 3.45: built-in keys, before any job starts
        runCatching { jobs.resumePending() }
        runCatching { com.videostudio.app.cloud.CloudMake.collectInBackground(this) }
        runCatching { com.videostudio.app.cloud.FreeCloud.tickInBackground(this) }
        runCatching { com.videostudio.app.data.SettingsBackup.watch(this) } // 3.37: keys survive a reinstall
        runCatching { com.videostudio.app.data.ApkArchive.archiveCurrent(this) } // 3.43: keep this version's APK so the owner can go back
        runCatching { com.videostudio.app.work.Languages.tickInBackground(this) } // 3.36: languages for Buffer-posted videos
        runCatching { com.videostudio.app.work.BufferQueue.tickInBackground(this) } // 3.48: paced Buffer posts
        if (settings.cloudJobs.isNotEmpty() || com.videostudio.app.cloud.FreeCloud.active(this) || settings.languagesPending.isNotEmpty() || settings.bufferPending.isNotEmpty()) runCatching { com.videostudio.app.work.BackgroundJob.scheduleWatch(this) }
        // 3.33: the moment the phone is online again (mobile data or Wi-Fi turned on), waiting jobs go on by themselves.
        runCatching {
            getSystemService(android.net.ConnectivityManager::class.java).registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    runCatching { jobs.resumePending(force = true) }
                    runCatching { com.videostudio.app.cloud.FreeCloud.tickInBackground(this@App) }
                    runCatching { com.videostudio.app.work.Languages.tickInBackground(this@App) }
                    runCatching { com.videostudio.app.work.BufferQueue.tickInBackground(this@App) }
                }
            })
        }
    }

    private var started = 0

    companion object {
        @Volatile var visible = false
    }
}
