package engine.update

import org.json.JSONArray

data class ReleaseInfo(val tag: String, val prerelease: Boolean, val apkUrl: String?, val notes: String)

/** Pure update logic: parse GitHub releases, compare versions, pick a newer installable release. */
object Updates {
    const val ALLOWED_PREFIX = "https://github.com/Fitzy1590/Echonews/releases/download/"

    fun parseReleases(json: String): List<ReleaseInfo> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { arr.getJSONObject(it) }.filter { !it.optBoolean("draft") }.map { r ->
            val assets = r.optJSONArray("assets") ?: JSONArray()
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }?.optString("browser_download_url")
            ReleaseInfo(r.getString("tag_name"), r.optBoolean("prerelease"), apk?.takeIf { it.startsWith(ALLOWED_PREFIX) }, r.optString("body"))
        }
    }

    /** Semver-ish: numeric core, then pre-release (any pre-release < the plain release). Leading "v" ignored. */
    fun compareVersions(a: String, b: String): Int {
        fun split(v: String) = v.trim().removePrefix("v").removePrefix("V").substringBefore('+').let { it.substringBefore('-') to it.substringAfter('-', "") }
        val (ca, pa) = split(a); val (cb, pb) = split(b)
        val na = ca.split('.').map { it.toIntOrNull() ?: 0 }; val nb = cb.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(na.size, nb.size, 3)) { val c = (na.getOrElse(i) { 0 }).compareTo(nb.getOrElse(i) { 0 }); if (c != 0) return c }
        if (pa.isEmpty() || pb.isEmpty()) return if (pa.isEmpty() && pb.isEmpty()) 0 else if (pa.isEmpty()) 1 else -1
        val ta = pa.split('.'); val tb = pb.split('.')
        for (i in 0 until maxOf(ta.size, tb.size)) {
            val x = ta.getOrNull(i) ?: return -1; val y = tb.getOrNull(i) ?: return 1
            val xi = x.toIntOrNull(); val yi = y.toIntOrNull()
            val c = if (xi != null && yi != null) xi.compareTo(yi) else x.compareTo(y)
            if (c != 0) return c
        }
        return 0
    }

    /** Newest release that has an APK and is strictly newer than [installed]; null if up to date. */
    fun pickUpdate(releases: List<ReleaseInfo>, installed: String): ReleaseInfo? =
        releases.filter { it.apkUrl != null }.maxWithOrNull { x, y -> compareVersions(x.tag, y.tag) }
            ?.takeIf { compareVersions(it.tag, installed) > 0 }
}
