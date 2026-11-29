package com.echonews

import engine.update.Updates
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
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
    /** Streams a release asset to [out]. Only this repo's release downloads are allowed; redirects (to GitHub's CDN) are followed. */
    fun download(url: String, out: File, onProgress: (Float) -> Unit) {
        require(url.startsWith(Updates.ALLOWED_PREFIX)) { "Unexpected download URL" }
        client.newCall(Request.Builder().url(url).header("User-Agent", "EchoNews-updater").build()).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            val body = r.body; val total = body.contentLength()
            check(total <= MAX_APK) { "APK too large" }
            var done = 0L
            body.byteStream().use { input -> out.outputStream().use { o ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    o.write(buf, 0, n); done += n; check(done <= MAX_APK) { "APK too large" }
                    if (total > 0) onProgress(done.toFloat() / total)
                }
            } }
            check(done > 0) { "Empty download" }
        }
    }
    private companion object { const val MAX_BYTES = 5L * 1024 * 1024; const val MAX_APK = 150L * 1024 * 1024 }
}
