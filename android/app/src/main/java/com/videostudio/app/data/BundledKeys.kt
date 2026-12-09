package com.videostudio.app.data

import android.content.Context
import java.security.MessageDigest

/**
 * 3.45 (owner): keys built into this APK, so a reinstall or another phone starts working with no setup.
 *
 * The build packs android/bundled-keys.txt (git-ignored; same "name = value" lines as VideoStudio-keys.txt) into
 * assets/bk.bin, lightly scrambled. On every start the app copies each built-in key into Settings only where that
 * setting is still empty, so a key typed in the app is never replaced. The no-key free AIs need none of this.
 */
object BundledKeys {
    private const val ASSET = "bk.bin"

    /** The built-in "name = value" text (empty when the APK carries no keys). */
    fun text(context: Context): String = runCatching {
        val data = context.assets.open(ASSET).use { it.readBytes() }
        unscramble(data)
    }.getOrDefault("")

    fun unscramble(data: ByteArray): String {
        val pad = MessageDigest.getInstance("SHA-256").digest("videostudio-bundled-keys-v1".toByteArray())
        return String(ByteArray(data.size) { (data[it].toInt() xor pad[it % pad.size].toInt() xor (it * 31 and 0xff)).toByte() })
    }

    /** How many keys this APK carries. */
    fun count(context: Context): Int = parse(text(context)).size

    /** Known key names to values, from the built-in text. */
    fun parse(text: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val eq = line.indexOf('=')
            if (eq <= 0) continue
            val name = line.substring(0, eq).trim()
            var value = line.substring(eq + 1).trim()
            if (value.contains(" #")) value = value.substringBefore(" #").trim()
            if (value.isEmpty() || KeysFile.FIELDS.none { it.pref == name }) continue
            out[name] = value
        }
        return out
    }

    /** Fills every empty key setting from the built-in keys. Returns how many were filled. Never overwrites. */
    fun apply(context: Context): Int {
        val keys = parse(text(context))
        if (keys.isEmpty()) return 0
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val e = prefs.edit()
        var n = 0
        for ((name, value) in keys) {
            if (prefs.getString(name, "").isNullOrBlank()) { e.putString(name, value); n++ }
        }
        if (n > 0) e.commit()
        return n
    }
}
