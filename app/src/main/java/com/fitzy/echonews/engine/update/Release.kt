package com.fitzy.echonews.engine.update

import org.json.JSONObject

const val RELEASES_API = "https://api.github.com/repos/Fitzy1590/Echonews/releases/latest"
private const val DOWNLOAD_PREFIX = "https://github.com/Fitzy1590/Echonews/releases/download/"

data class Release(val tag: String, val notes: String, val apkUrl: String, val size: Long, val sha256: String?)

/** The APK of a GitHub release, only when it is served from this repository. */
fun parseRelease(json: String): Release? = runCatching {
    val o = JSONObject(json)
    val assets = o.getJSONArray("assets")
    val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.first {
        it.getString("name").endsWith(".apk") && it.getString("browser_download_url").startsWith(DOWNLOAD_PREFIX)
    }
    Release(o.getString("tag_name"), o.optString("body"), apk.getString("browser_download_url"), apk.optLong("size"),
        apk.optString("digest").removePrefix("sha256:").takeIf { it.isNotEmpty() && it != "null" })
}.getOrNull()

private fun numbers(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

/** Compares dotted version numbers; a suffix such as -alpha is ignored. */
fun isNewer(tag: String, current: String): Boolean {
    val a = numbers(tag); val b = numbers(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
        if (d != 0) return d > 0
    }
    return false
}
