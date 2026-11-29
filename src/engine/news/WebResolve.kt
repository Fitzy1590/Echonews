package engine.news

import org.json.JSONTokener

/** True for a real publisher page: http(s), not a Google/gstatic host (Google News interstitials, consent, accounts). */
fun isPublisherUrl(url: String): Boolean = runCatching {
    val u = java.net.URI(url)
    val h = u.host?.lowercase() ?: return false
    (u.scheme == "https" || u.scheme == "http") && !(h == "google.com" || h.endsWith(".google.com") || h.endsWith(".gstatic.com") || h.endsWith(".googleusercontent.com"))
}.getOrDefault(false)

/** Decodes WebView.evaluateJavascript's JSON-encoded result into a plain string ("null" -> null). */
fun jsStringResult(raw: String?): String? {
    if (raw == null || raw == "null") return null
    return runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
}
