package com.nmsd.clipforge.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class AppConfig(
    val geminiKey: String = "",
    val geminiModel: String = SecureStore.DEFAULT_MODEL,
    val groqKey: String = "",
    val ytClientId: String = "",
    val ytClientSecret: String = "",
    val ytRefreshToken: String = "",
    val ytChannelId: String = "",
    val ytChannelTitle: String = "",
    val ytChannelThumb: String = "",
    val defaultPrivacy: String = "public",
    val defaults: ProjectSettings = ProjectSettings(),
) {
    val youtubeConnected: Boolean get() = ytRefreshToken.isNotBlank()
    val aiReady: Boolean get() = geminiKey.isNotBlank()
}

/** All secrets (API keys, OAuth client secret, refresh token) live in Keystore-backed encrypted prefs. */
object SecureStore {
    const val DEFAULT_MODEL = "gemini-2.5-flash"
    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val _config = MutableStateFlow(AppConfig())
    val config: StateFlow<AppConfig> get() = _config

    fun init(context: Context) {
        if (::prefs.isInitialized) return
        prefs = try {
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context, "clipforge_secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        } catch (t: Throwable) {
            // Corrupted keystore entry (e.g. after restore) - start clean rather than crash.
            context.deleteSharedPreferences("clipforge_secure")
            val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            EncryptedSharedPreferences.create(
                context, "clipforge_secure", key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
        _config.value = load()
    }

    private fun load(): AppConfig = AppConfig(
        geminiKey = prefs.getString("gemini_key", "") ?: "",
        geminiModel = prefs.getString("gemini_model", DEFAULT_MODEL)?.ifBlank { DEFAULT_MODEL } ?: DEFAULT_MODEL,
        groqKey = prefs.getString("groq_key", "") ?: "",
        ytClientId = prefs.getString("yt_client_id", "") ?: "",
        ytClientSecret = prefs.getString("yt_client_secret", "") ?: "",
        ytRefreshToken = prefs.getString("yt_refresh_token", "") ?: "",
        ytChannelId = prefs.getString("yt_channel_id", "") ?: "",
        ytChannelTitle = prefs.getString("yt_channel_title", "") ?: "",
        ytChannelThumb = prefs.getString("yt_channel_thumb", "") ?: "",
        defaultPrivacy = prefs.getString("default_privacy", "public") ?: "public",
        defaults = prefs.getString("defaults", null)?.let {
            runCatching { json.decodeFromString<ProjectSettings>(it) }.getOrNull()
        } ?: ProjectSettings(),
    )

    fun update(block: (AppConfig) -> AppConfig) {
        val c = block(_config.value)
        prefs.edit()
            .putString("gemini_key", c.geminiKey.trim())
            .putString("gemini_model", c.geminiModel.trim())
            .putString("groq_key", c.groqKey.trim())
            .putString("yt_client_id", c.ytClientId.trim())
            .putString("yt_client_secret", c.ytClientSecret.trim())
            .putString("yt_refresh_token", c.ytRefreshToken)
            .putString("yt_channel_id", c.ytChannelId)
            .putString("yt_channel_title", c.ytChannelTitle)
            .putString("yt_channel_thumb", c.ytChannelThumb)
            .putString("default_privacy", c.defaultPrivacy)
            .putString("defaults", json.encodeToString(c.defaults))
            .apply()
        _config.value = c
    }
}
