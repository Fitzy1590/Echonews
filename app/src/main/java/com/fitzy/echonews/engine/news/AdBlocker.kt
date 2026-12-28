package com.fitzy.echonews.engine.news

/** Host-suffix ad and tracker blocking for the web views and for article images. */
object AdBlocker {
    private val hosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "googletagservices.com", "googletagmanager.com",
        "google-analytics.com", "adservice.google.com", "amazon-adsystem.com", "adnxs.com", "adsrvr.org", "criteo.com", "criteo.net",
        "taboola.com", "outbrain.com", "rubiconproject.com", "pubmatic.com", "openx.net", "casalemedia.com", "indexww.com",
        "scorecardresearch.com", "quantserve.com", "chartbeat.com", "chartbeat.net", "moatads.com", "adsafeprotected.com",
        "advertising.com", "teads.tv", "sharethrough.com", "33across.com", "smartadserver.com", "bidswitch.net", "yieldmo.com",
        "media.net", "mgid.com", "revcontent.com", "zergnet.com", "permutive.com", "hotjar.com", "krxd.net", "bluekai.com",
        "demdex.net", "facebook.net", "ads-twitter.com", "onesignal.com", "piano.io", "tinypass.com",
    )

    fun isBlocked(host: String?): Boolean {
        var h = host?.lowercase() ?: return false
        while (true) {
            if (h in hosts) return true
            val dot = h.indexOf('.')
            if (dot < 0) return false
            h = h.substring(dot + 1)
        }
    }

    /** Hides ad slots that are served from the publisher's own host. */
    const val HIDE_CSS = "ins.adsbygoogle,[id^=google_ads],[id^=div-gpt-ad],[class*=advert],[class*=ad-slot],[class*=ad-container]," +
        "[data-ad-slot],[class*=taboola],[class*=outbrain],[id*=taboola],[id*=outbrain]{display:none!important}"
}
