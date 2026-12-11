package com.nmsd.clipforge.youtube

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import com.nmsd.clipforge.ai.ApiException
import com.nmsd.clipforge.ai.Http
import com.nmsd.clipforge.ai.await
import com.nmsd.clipforge.data.SecureStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.FormBody
import okhttp3.Request
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URLDecoder
import java.security.MessageDigest
import java.security.SecureRandom
import android.util.Base64
import kotlin.coroutines.resume

/**
 * OAuth 2.0 for installed apps using YOUR OWN Google Cloud OAuth client (client ID + client secret).
 * Create the client as type "Desktop app"; Google allows the 127.0.0.1 loopback redirect for that type.
 * Flow: PKCE + loopback server on 127.0.0.1:<random port> + Chrome Custom Tab (Google blocks WebViews).
 */
object YouTubeAuth {
    const val SCOPES = "https://www.googleapis.com/auth/youtube.upload https://www.googleapis.com/auth/youtube.readonly"
    private val refreshLock = Mutex()
    @Volatile private var accessToken: String? = null
    @Volatile private var expiresAt = 0L

    suspend fun signIn(context: Context, clientId: String, clientSecret: String) {
        val verifier = randomUrlSafe(64)
        val challenge = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        val state = randomUrlSafe(16)
        val server = withContext(Dispatchers.IO) { ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")) }
        val redirect = "http://127.0.0.1:${server.localPort}"
        try {
            val url = Uri.parse("https://accounts.google.com/o/oauth2/v2/auth").buildUpon()
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("redirect_uri", redirect)
                .appendQueryParameter("response_type", "code")
                .appendQueryParameter("scope", SCOPES)
                .appendQueryParameter("code_challenge", challenge)
                .appendQueryParameter("code_challenge_method", "S256")
                .appendQueryParameter("access_type", "offline")
                .appendQueryParameter("prompt", "consent")
                .appendQueryParameter("state", state)
                .build()
            withContext(Dispatchers.Main) {
                val tab = CustomTabsIntent.Builder().setShowTitle(true).build()
                if (context !is android.app.Activity) tab.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                tab.launchUrl(context, url)
            }
            val params = withTimeout(10 * 60_000) { awaitRedirect(server) }
            // Close the browser tab and bring ClipForge back to the front.
            withContext(Dispatchers.Main) {
                runCatching {
                    context.startActivity(Intent(context, com.nmsd.clipforge.MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                }
            }
            params["error"]?.let { throw ApiException(401, "Google sign-in was cancelled: $it") }
            if (params["state"] != state) throw ApiException(401, "Sign-in state mismatch, please try again")
            val code = params["code"] ?: throw ApiException(401, "No authorization code received")

            val body = FormBody.Builder()
                .add("code", code).add("client_id", clientId).add("client_secret", clientSecret)
                .add("redirect_uri", redirect).add("grant_type", "authorization_code").add("code_verifier", verifier)
                .build()
            val json = tokenCall(body)
            val refresh = json["refresh_token"]?.jsonPrimitive?.contentOrNull
                ?: throw ApiException(400, "Google did not return a refresh token. Remove the app's access at myaccount.google.com/permissions and connect again.")
            accessToken = json["access_token"]!!.jsonPrimitive.content
            expiresAt = System.currentTimeMillis() + (json["expires_in"]?.jsonPrimitive?.long ?: 3600) * 1000 - 60_000
            SecureStore.update { it.copy(ytClientId = clientId, ytClientSecret = clientSecret, ytRefreshToken = refresh) }
            val ch = YouTubeApi.myChannel()
            SecureStore.update { it.copy(ytChannelId = ch.id, ytChannelTitle = ch.title, ytChannelThumb = ch.thumbnail ?: "") }
        } finally {
            withContext(Dispatchers.IO) { runCatching { server.close() } }
        }
    }

    private suspend fun awaitRedirect(server: ServerSocket): Map<String, String> = withContext(Dispatchers.IO) {
        suspendCancellableCoroutine { cont ->
            cont.invokeOnCancellation { runCatching { server.close() } }
            try {
                while (true) {
                    val socket = server.accept()
                    socket.use { s ->
                        val reader = s.getInputStream().bufferedReader()
                        val requestLine = reader.readLine() ?: ""
                        val path = requestLine.split(" ").getOrNull(1) ?: "/"
                        val ok = path.contains("code=") || path.contains("error=")
                        val html = if (ok) PAGE_DONE else "<html><body></body></html>"
                        val bytes = html.toByteArray()
                        s.getOutputStream().apply {
                            write("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
                            write(bytes); flush()
                        }
                        if (ok) {
                            val query = path.substringAfter('?', "")
                            val map = query.split('&').filter { it.contains('=') }.associate {
                                URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8")
                            }
                            if (cont.isActive) cont.resume(map)
                            return@suspendCancellableCoroutine
                        }
                    }
                }
            } catch (e: Exception) {
                if (cont.isActive) cont.resumeWith(Result.failure(e))
            }
        }
    }

    suspend fun token(): String = refreshLock.withLock {
        accessToken?.let { if (System.currentTimeMillis() < expiresAt) return it }
        val c = SecureStore.config.value
        if (c.ytRefreshToken.isBlank()) throw ApiException(401, "YouTube is not connected. Open Accounts and connect your channel.")
        val body = FormBody.Builder()
            .add("client_id", c.ytClientId).add("client_secret", c.ytClientSecret)
            .add("refresh_token", c.ytRefreshToken).add("grant_type", "refresh_token")
            .build()
        val json = tokenCall(body)
        val t = json["access_token"]!!.jsonPrimitive.content
        accessToken = t
        expiresAt = System.currentTimeMillis() + (json["expires_in"]?.jsonPrimitive?.long ?: 3600) * 1000 - 60_000
        t
    }

    private suspend fun tokenCall(body: FormBody) = run {
        val req = Request.Builder().url("https://oauth2.googleapis.com/token").post(body).build()
        val text = Http.client.newCall(req).await().use { r ->
            val t = r.body?.string() ?: ""
            if (!r.isSuccessful) {
                if (t.contains("invalid_grant")) SecureStore.update { it.copy(ytRefreshToken = "") }
                throw ApiException(r.code, "Google token error: ${t.take(300)}")
            }
            t
        }
        Http.json.parseToJsonElement(text).jsonObject
    }

    fun signOut() {
        accessToken = null; expiresAt = 0
        SecureStore.update { it.copy(ytRefreshToken = "", ytChannelId = "", ytChannelTitle = "", ytChannelThumb = "") }
    }

    private fun randomUrlSafe(bytes: Int): String {
        val b = ByteArray(bytes).also { SecureRandom().nextBytes(it) }
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private const val PAGE_DONE = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>body{font-family:sans-serif;background:#0b0b12;color:#fff;display:flex;align-items:center;justify-content:center;height:100vh;margin:0;text-align:center}
h1{background:linear-gradient(90deg,#7c3aed,#ec4899);-webkit-background-clip:text;color:transparent}</style></head>
<body><div><h1>ClipForge AI</h1><p>YouTube connected. You can close this tab and return to the app.</p></div></body></html>"""
}
