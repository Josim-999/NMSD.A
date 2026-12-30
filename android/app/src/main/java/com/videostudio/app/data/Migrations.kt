package com.videostudio.app.data

import android.content.Context

/**
 * Keeps data from older versions working after an update. Runs once at start-up.
 *
 * Rules for every future change, so updates never lose videos or settings:
 * - never rename or remove a key in project.json or Settings; add new ones with defaults;
 * - readers use optString/optInt with defaults (see Project.fromJson);
 * - when data must change shape, bump [CURRENT] and add a step to [run].
 */
object Migrations {
    /** Version of the stored data this app writes. 1 = Video Studio 1.0 to 1.3. */
    const val CURRENT = 3

    /**
     * 3.58, owner: "everything should be in Bengali language": new videos are in Bangla from now on, with a Dhaka voice.
     * Once only (English stays one tap away), and videos already made keep their own language.
     */
    fun toBangla(prefs: android.content.SharedPreferences) {
        prefs.edit().putString("language", "Bangla").putString("voice", "bn-BD-PradeepNeural").putBoolean(BANGLA_FLAG, true).apply()
    }
    const val BANGLA_FLAG = "bangla_v358"

    fun run(context: Context, store: ProjectStore) {
        val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        val from = prefs.getInt("data_version", 0)
        if (from >= CURRENT) return
        if (from < 1) {
            // 1.1 kept an Upload-Post key and accounts; 1.2 removed that service.
            prefs.edit()
                .remove("social_api_key").remove("social_profile").remove("social_connected")
                .remove("social_names").remove("social_targets")
                .apply()
        }
        if (from < 2) {
            // 3.1: every video gets a different look and colour palette: all looks and Auto palette.
            prefs.edit().putString("look_mode", "mix").putString("palette", "auto").apply()
        }
        if (from < 3) toBangla(prefs)
        // Future steps go here: if (from < 4) { ... }
        store.reload()
        prefs.edit().putInt("data_version", CURRENT).apply()
    }
}
