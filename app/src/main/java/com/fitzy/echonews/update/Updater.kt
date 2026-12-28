package com.fitzy.echonews.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.fitzy.echonews.engine.update.RELEASES_API
import com.fitzy.echonews.engine.update.Release
import com.fitzy.echonews.engine.update.isNewer
import com.fitzy.echonews.engine.update.parseRelease
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private const val MAX_APK_BYTES = 300L * 1024 * 1024

/** Finds a newer GitHub release, downloads its APK and hands it to Android's installer, which asks the user. */
class Updater(private val context: Context, private val current: String) {
    private val client = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private fun request(url: String) = Request.Builder().url(url).header("User-Agent", "EchoNews-updater").build()

    /** The newer release, or null when this is the latest. Throws when GitHub cannot be reached. */
    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        client.newCall(request(RELEASES_API)).execute().use { r ->
            if (r.code == 404) return@use null // no release yet
            check(r.isSuccessful) { "HTTP ${r.code}" }
            parseRelease(r.body.string())?.takeIf { isNewer(it.tag, current) }
        }
    }

    suspend fun download(release: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { deleteRecursively(); mkdirs() }
        val apk = File(dir, "EchoNews.apk")
        val hash = MessageDigest.getInstance("SHA-256")
        client.newCall(request(release.apkUrl)).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code}" }
            val input = r.body.byteStream()
            apk.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    ensureActive()
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    check(total <= MAX_APK_BYTES) { "Update too large" }
                    out.write(buffer, 0, n); hash.update(buffer, 0, n)
                    if (release.size > 0) progress(total.toFloat() / release.size)
                }
            }
        }
        val got = hash.digest().joinToString("") { "%02x".format(it) }
        check(release.sha256 == null || got.equals(release.sha256, true)) { "Download was damaged" }
        @Suppress("DEPRECATION")
        check(context.packageManager.getPackageArchiveInfo(apk.path, 0)?.packageName == context.packageName) { "Not an EchoNews build" }
        apk
    }

    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
