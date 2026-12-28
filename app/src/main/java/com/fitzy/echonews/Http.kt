package com.fitzy.echonews

import com.fitzy.echonews.engine.news.readCapped
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Blocking https GET with size cap. Call off the main thread. */
class Http(cacheDir: File? = null, builder: OkHttpClient.Builder = OkHttpClient.Builder()) {
    // The cache also gives conditional GET (ETag / If-Modified-Since, F1-AC6).
    private val client = builder.connectTimeout(10, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS)
        .cache(cacheDir?.let { Cache(it, CACHE_BYTES) }).build()

    fun get(url: String): String {
        require(url.startsWith("https://")) { "https only" }
        val req = Request.Builder().url(url).header("User-Agent", "Mozilla/5.0 (Linux; Android 14) EchoNews/0.1").build()
        return try { read(req) } catch (offline: IOException) {
            // No network: fall back to the saved copy, however old.
            try { read(req.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build()) } catch (_: Exception) { throw offline }
        }
    }

    private fun read(req: Request): String {
        client.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            val body = r.body
            val bytes = readCapped(body.byteStream(), MAX_BYTES)
            return bytes.toString(body.contentType()?.charset(Charsets.UTF_8) ?: Charsets.UTF_8)
        }
    }
    private companion object { const val MAX_BYTES = 5L * 1024 * 1024; const val CACHE_BYTES = 20L * 1024 * 1024 }
}
