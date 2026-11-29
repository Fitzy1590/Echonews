package com.echonews

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import engine.update.ReleaseInfo
import engine.update.Updates
import java.io.File

/** Checks GitHub Releases, downloads the APK, and hands it to the system installer (Android verifies the signing key). */
class Updater(private val app: Application, private val http: Http) {
    @Suppress("DEPRECATION")
    val installed: String get() = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0"

    /** Blocking. Returns the newer release, or null if up to date. */
    fun check(): ReleaseInfo? = Updates.pickUpdate(Updates.parseReleases(http.get(RELEASES_URL)), installed)

    /** Blocking. */
    fun download(r: ReleaseInfo, onProgress: (Float) -> Unit): File {
        val f = File(File(app.cacheDir, "updates").apply { mkdirs() }, "EchoNews.apk")
        http.download(r.apkUrl ?: error("No APK on release"), f, onProgress)
        return f
    }

    fun canInstall(): Boolean = app.packageManager.canRequestPackageInstalls()
    fun permissionIntent(): Intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", apk)
        return Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object { const val RELEASES_URL = "https://api.github.com/repos/Fitzy1590/Echonews/releases?per_page=10" }
}
