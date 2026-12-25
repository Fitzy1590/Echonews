package com.fitzy.echonews.components.reader

import com.fitzy.echonews.engine.news.ArticleExtractor
import com.fitzy.echonews.engine.news.Extraction
import com.fitzy.echonews.engine.news.FallbackReason
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.news.CanonicalUrlResolver
import com.fitzy.echonews.engine.news.canonicalUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

sealed interface Loaded {
    data class Article(val url: String, val article: Extraction.Ok) : Loaded
    /** Clean extraction impossible; show the original page. [url] is the best page to show. */
    data class FullWeb(val url: String, val reason: String) : Loaded
}

/** A page after its scripts ran. */
data class Rendered(val url: String, val html: String)

/**
 * Google News item -> publisher URL (publisher RSS, else a hidden WebView) -> clean article, or a Full Web fallback.
 * [render] is also the second try when a plain download fails or yields no readable text.
 */
class ArticleLoader(private val get: (String) -> String, private val render: suspend (String) -> Rendered? = { null }) {
    private val resolver = CanonicalUrlResolver { u -> runCatching { get(u) }.getOrNull() }

    suspend fun load(item: FeedItem): Loaded = withContext(Dispatchers.IO) {
        val google = runCatching { URI(item.link).host == "news.google.com" }.getOrDefault(false)
        val url = if (google) resolver.resolve(item) else item.link
        val html = url?.let { runCatching { get(it) }.getOrNull() }
        val first = if (url != null && html != null) ArticleExtractor.extract(html, url) else null
        if (first is Extraction.Ok) return@withContext Loaded.Article(canonicalUrl(html!!, url!!), first)
        if (first is Extraction.NeedsFullWeb && first.reason == FallbackReason.PAYWALL) return@withContext Loaded.FullWeb(url!!, "Paywalled article")

        val page = render(url ?: item.link)
            ?: return@withContext Loaded.FullWeb(url ?: item.link, if (url == null) "Could not open the publisher page" else "Could not download the article")
        when (val ex = ArticleExtractor.extract(page.html, page.url)) {
            is Extraction.Ok -> Loaded.Article(canonicalUrl(page.html, page.url), ex)
            is Extraction.NeedsFullWeb -> Loaded.FullWeb(page.url, when (ex.reason) {
                FallbackReason.PAYWALL -> "Paywalled article"
                FallbackReason.SCRIPT_REQUIRED -> "Page needs JavaScript"
                FallbackReason.TOO_SHORT -> "Not enough readable text"
            })
        }
    }
}
