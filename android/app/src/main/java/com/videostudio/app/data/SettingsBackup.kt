package com.videostudio.app.data

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 3.37 (owner: "I reinstalled the app and the script error is back; solve it permanently"): uninstalling Android apps
 * deletes their settings, so every free AI key was gone and only one Gemini key was left. Now the settings (AI keys,
 * voice, style, sign-ins) are kept, encrypted, in Download/VideoStudio/VideoStudio-settings.vsbak, a folder Android
 * keeps after an uninstall. It is updated a few seconds after any change. After a reinstall the app sees its keys are
 * missing and offers one tap to bring them back. The file only opens on this phone with this app (its key comes from
 * the app's own Android ID, which survives a reinstall); other apps cannot read the keys from it.
 */
object SettingsBackup {
    const val FILE = "VideoStudio-settings.vsbak"
    private val MAGIC = "VSK1".toByteArray()
    /** Never saved: per-install state that would be wrong after a reinstall. */
    private val SKIP = listOf("backup_", "cloud_free_jobs", "cloud_jobs", "languages_pending", "asked_battery", "gpu_")
    /** The settings that hold AI keys: when none is set, the app was (re)installed and needs its keys back. */
    val KEY_PREFS = listOf("gemini_key", "gemini_free_keys", "zai_key", "nvidia_key", "groq_key", "openrouter_key", "mistral_key",
        "alibaba_key", "cerebras_key", "sambanova_key", "github_models_key", "huggingface_key", "cohere_key")

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** True when at least one AI key is set (a fresh install has none). */
    fun hasKeys(context: Context): Boolean = prefs(context).all.any { (k, v) ->
        (k in KEY_PREFS || k.endsWith("_key")) && v is String && v.isNotBlank()
    }

    /** True when there is any free AI key (free Gemini keys or a backup AI), not only the paid Gemini key. */
    fun hasFreeKeys(context: Context): Boolean = prefs(context).all.any { (k, v) ->
        k != "gemini_key" && (k == "gemini_free_keys" || (k.endsWith("_key") && k !in NOT_AI)) && v is String && v.isNotBlank()
    }
    private val NOT_AI = setOf("pexels_key", "pixabay_key", "autopost_key", "buffer_key")

    fun export(context: Context): JSONObject {
        val o = JSONObject()
        for ((k, v) in prefs(context).all) {
            if (SKIP.any { k.startsWith(it) } || v == null) continue
            when (v) {
                is String -> o.put(k, JSONObject().put("t", "s").put("v", v))
                is Boolean -> o.put(k, JSONObject().put("t", "b").put("v", v))
                is Int -> o.put(k, JSONObject().put("t", "i").put("v", v))
                is Long -> o.put(k, JSONObject().put("t", "l").put("v", v))
                is Float -> o.put(k, JSONObject().put("t", "f").put("v", v.toDouble()))
                is Set<*> -> o.put(k, JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() })))
            }
        }
        return o
    }

    /** Puts the saved settings back. Returns how many were restored. */
    fun import(context: Context, o: JSONObject): Int {
        val e = prefs(context).edit()
        var n = 0
        for (k in o.keys()) {
            if (SKIP.any { k.startsWith(it) }) continue
            val x = o.optJSONObject(k) ?: continue
            when (x.optString("t")) {
                "s" -> e.putString(k, x.getString("v"))
                "b" -> e.putBoolean(k, x.getBoolean("v"))
                "i" -> e.putInt(k, x.getInt("v"))
                "l" -> e.putLong(k, x.getLong("v"))
                "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                "set" -> e.putStringSet(k, x.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() })
                else -> continue
            }
            n++
        }
        e.commit()
        // 3.58: a backup from before the Bangla update must not bring English back.
        if (n > 0 && !o.has(Migrations.BANGLA_FLAG)) Migrations.toBangla(prefs(context))
        return n
    }

    /** This phone + this app's own secret (Android ID is different for every app and survives a reinstall). */
    @SuppressLint("HardwareIds")
    fun secret(context: Context): ByteArray {
        val id = android.provider.Settings.Secure.getString(context.contentResolver, android.provider.Settings.Secure.ANDROID_ID).orEmpty()
        return MessageDigest.getInstance("SHA-256").digest("vs-settings|${context.packageName}|$id".toByteArray())
    }

    fun seal(key: ByteArray, json: JSONObject): ByteArray {
        val plain = ByteArrayOutputStream().also { b -> GZIPOutputStream(b).use { it.write(json.toString().toByteArray()) } }.toByteArray()
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv)) }
        return MAGIC + iv + c.doFinal(plain)
    }

    /** Null when the file is not a settings backup or was made on another phone. */
    fun open(key: ByteArray, data: ByteArray): JSONObject? = runCatching {
        if (data.size < 32 || !data.copyOfRange(0, 4).contentEquals(MAGIC)) return null
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, data.copyOfRange(4, 16)))
        }
        val plain = c.doFinal(data, 16, data.size - 16)
        JSONObject(GZIPInputStream(ByteArrayInputStream(plain)).use { String(it.readBytes()) })
    }.getOrNull()

    /**
     * Writes the backup now. Never when no AI key is set: a fresh install must not replace a good backup with an
     * empty one. Returns true when it was written.
     */
    @Synchronized
    fun save(context: Context): Boolean {
        if (!hasKeys(context) || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        val bytes = seal(secret(context), export(context))
        val cr = context.contentResolver
        val p = prefs(context)
        val known = p.getString("backup_uri", "").orEmpty()
        if (known.isNotBlank()) {
            val ok = runCatching { cr.openOutputStream(Uri.parse(known), "wt")!!.use { it.write(bytes) }; true }.getOrDefault(false)
            if (ok) { p.edit().putLong("backup_saved", System.currentTimeMillis()).apply(); return true }
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, FILE)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/VideoStudio")
        }
        val uri = runCatching { cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) }.getOrNull() ?: return false
        val ok = runCatching { cr.openOutputStream(uri, "wt")!!.use { it.write(bytes) }; true }.getOrDefault(false)
        if (ok) p.edit().putString("backup_uri", uri.toString()).putLong("backup_saved", System.currentTimeMillis()).apply()
        return ok
    }

    /**
     * Reads any Video Studio file the owner picked and brings the settings/keys back. Tries, in order: the encrypted
     * .vsbak backup, then the plain keys file (VideoStudio-keys.txt), then a plain settings JSON. Returns how many
     * settings/keys were set, or null when the file is none of these. So "Restore" and "Import" both accept any of them.
     */
    fun restore(context: Context, uri: Uri): Int? {
        val data = runCatching { context.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }.getOrNull() ?: return null
        var n: Int? = null
        // 1) the encrypted backup made by this app on this phone.
        open(secret(context), data)?.let { n = import(context, it) }
        if (n == null) {
            val text = runCatching { String(data, Charsets.UTF_8) }.getOrDefault("")
            // 2) the fill-in keys file (pref = value lines). 3) a plain settings JSON export.
            if (text.contains("=") && KeysFile.FIELDS.any { text.contains(it.pref) }) n = KeysFile.import(context, text).takeIf { it > 0 }
            if (n == null && text.trimStart().startsWith("{")) runCatching { import(context, org.json.JSONObject(text)) }.getOrNull()?.takeIf { it > 0 }?.let { n = it }
        }
        if (n == null) return null
        // This install writes its own file from now on (the old one belongs to the removed install).
        prefs(context).edit().remove("backup_uri").apply()
        save(context)
        return n
    }

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private var pending: Runnable? = null
    private val listeners = HashMap<Context, android.content.SharedPreferences.OnSharedPreferenceChangeListener>()

    /** Saves the backup a few seconds after any setting changes (several changes in a row are saved once). */
    fun watch(context: Context) {
        val app = context.applicationContext
        if (listeners.containsKey(app)) return
        val l = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key != null && SKIP.any { key.startsWith(it) }) return@OnSharedPreferenceChangeListener
            pending?.let { handler.removeCallbacks(it) }
            pending = Runnable { kotlin.concurrent.thread(name = "settings-backup") { runCatching { save(app) } } }.also { handler.postDelayed(it, 5_000) }
        }
        listeners[app] = l
        prefs(app).registerOnSharedPreferenceChangeListener(l)
        kotlin.concurrent.thread(name = "settings-backup") { runCatching { save(app) } }
    }
}
