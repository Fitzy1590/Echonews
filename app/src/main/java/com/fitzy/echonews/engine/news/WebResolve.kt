package com.fitzy.echonews.engine.news

/** True for a real publisher page: http(s), not a Google host (Google News interstitials, consent, accounts). */
fun isPublisherUrl(url: String): Boolean = runCatching {
    val u = java.net.URI(url)
    val h = u.host?.lowercase() ?: return false
    (u.scheme == "https" || u.scheme == "http") && !(h == "google.com" || h.endsWith(".google.com") || h.endsWith(".gstatic.com") || h.endsWith(".googleusercontent.com"))
}.getOrDefault(false)
