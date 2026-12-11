package com.nmsd.clipforge.ai

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object Http {
    val json = Json { ignoreUnknownKeys = true; isLenient = true; explicitNulls = false; coerceInputValues = true }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.MINUTES) // long video analysis can take minutes
        .writeTimeout(15, TimeUnit.MINUTES)
        .retryOnConnectionFailure(true)
        .build()
}

class ApiException(val code: Int, message: String) : IOException(message)

/** Cancellable suspend wrapper around OkHttp. */
suspend fun Call.await(): Response = suspendCancellableCoroutine { cont ->
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) { if (!cont.isCancelled) cont.resumeWithException(e) }
        override fun onResponse(call: Call, response: Response) { cont.resume(response) }
    })
    cont.invokeOnCancellation { runCatching { cancel() } }
}

/** Removes ```json fences and leading prose that LLMs sometimes add. */
fun cleanJson(text: String): String {
    var t = text.trim()
    if (t.startsWith("```")) {
        t = t.removePrefix("```json").removePrefix("```JSON").removePrefix("```")
        t = t.substringBeforeLast("```")
    }
    val firstObj = t.indexOfFirst { it == '{' || it == '[' }
    if (firstObj > 0) t = t.substring(firstObj)
    return t.trim()
}
