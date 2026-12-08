package com.videostudio.app.data

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 3.43: "take back an update" — go back to a previous version.
 *
 * Android does not let an app downgrade itself, and installing an older APK over a newer one is refused unless the newer
 * one is uninstalled first. So the only honest way to roll back is to keep the earlier APK and let the owner reinstall
 * it. This keeps a copy of every version the app runs, in Download/VideoStudio/versions (a folder a reinstall does not
 * erase), newest few only. The Settings card then opens an older copy so the owner can put it back. Keys survive the
 * uninstall/downgrade (SettingsBackup, 3.37), so nothing is lost: restore them afterwards.
 */
object ApkArchive {
    const val DIR = "Download/VideoStudio/versions"
    private const val KEEP = 4
    private fun prefs(c: Context) = c.getSharedPreferences("apk_archive", Context.MODE_PRIVATE)

    data class Version(val name: String, val code: Long, val uri: Uri, val savedAt: Long)

    private fun currentName(c: Context): String =
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"

    private fun currentCode(c: Context): Long = runCatching {
        val pi = c.packageManager.getPackageInfo(c.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pi.longVersionCode else @Suppress("DEPRECATION") pi.versionCode.toLong()
    }.getOrDefault(0L)

    /** Copies the running APK into the versions folder once per version, and prunes to the newest few. Safe to call on
     *  every launch; it does nothing when this version is already saved. */
    @Synchronized
    fun archiveCurrent(c: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        val name = currentName(c); val code = currentCode(c)
        val list = load(c)
        if (list.any { it.code == code }) { prune(c); return }
        val src = runCatching { File(c.applicationInfo.sourceDir) }.getOrNull() ?: return
        if (!src.exists()) return
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "VideoStudio-$name.apk")
            put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.MediaColumns.RELATIVE_PATH, DIR)
        }
        val uri = runCatching { c.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return
        val ok = runCatching {
            c.contentResolver.openOutputStream(uri, "wt")!!.use { out -> src.inputStream().use { it.copyTo(out) } }; true
        }.getOrDefault(false)
        if (!ok) { runCatching { c.contentResolver.delete(uri, null, null) }; return }
        save(c, list + Version(name, code, uri, System.currentTimeMillis()))
        prune(c)
    }

    /** Versions saved on this phone, newest first; the one running now is marked by [currentCode]. */
    fun versions(c: Context): List<Version> = load(c).sortedByDescending { it.code }

    fun currentCodeOf(c: Context): Long = currentCode(c)

    /** Opens an archived APK so the system installer can put that version back. Returns false if it could not start. */
    fun openForInstall(c: Context, v: Version): Boolean = runCatching {
        c.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(v.uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)

    private fun prune(c: Context) {
        val list = load(c).sortedByDescending { it.code }
        if (list.size <= KEEP) return
        val keep = list.take(KEEP)
        for (old in list.drop(KEEP)) if (old.code != currentCode(c)) runCatching { c.contentResolver.delete(old.uri, null, null) }
        save(c, keep + list.drop(KEEP).filter { it.code == currentCode(c) })
    }

    private fun load(c: Context): List<Version> = runCatching {
        val arr = JSONArray(prefs(c).getString("versions", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Version(o.getString("name"), o.getLong("code"), Uri.parse(o.getString("uri")), o.optLong("at"))
        }
    }.getOrDefault(emptyList())

    private fun save(c: Context, list: List<Version>) {
        val arr = JSONArray()
        list.distinctBy { it.code }.forEach {
            arr.put(JSONObject().put("name", it.name).put("code", it.code).put("uri", it.uri.toString()).put("at", it.savedAt))
        }
        prefs(c).edit().putString("versions", arr.toString()).apply()
    }
}
