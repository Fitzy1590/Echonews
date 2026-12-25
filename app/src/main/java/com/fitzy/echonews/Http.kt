package com.fitzy.echonews

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** Blocking https GET with size cap. Call off the main thread. */
class Http {
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    fun get(url: String): String {
        require(url.startsWith("https://")) { "https only" }
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Linux; Android 14) EchoNews/0.1").build()
        client.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            val body = r.body
            check(body.contentLength() <= MAX_BYTES) { "Response too large" }
            return body.string()
        }
    }
    private companion object { const val MAX_BYTES = 5L * 1024 * 1024 }
}
