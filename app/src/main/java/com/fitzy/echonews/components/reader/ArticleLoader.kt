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

/** Google News item -> publisher URL (via publisher RSS) -> HTML -> clean article, or a Full Web fallback. */
class ArticleLoader(private val get: (String) -> String) {
    private val resolver = CanonicalUrlResolver { u -> runCatching { get(u) }.getOrNull() }

    suspend fun load(item: FeedItem): Loaded = withContext(Dispatchers.IO) {
        val google = runCatching { URI(item.link).host == "news.google.com" }.getOrDefault(false)
        val url = if (google) resolver.resolve(item) else item.link
        if (url == null) return@withContext Loaded.FullWeb(item.link, "Publisher article not found in its feed")
        val html = runCatching { get(url) }.getOrNull() ?: return@withContext Loaded.FullWeb(url, "Could not download the article")
        when (val ex = ArticleExtractor.extract(html)) {
            is Extraction.Ok -> Loaded.Article(canonicalUrl(html, url), ex)
            is Extraction.NeedsFullWeb -> Loaded.FullWeb(url, when (ex.reason) {
                FallbackReason.PAYWALL -> "Paywalled article"
                FallbackReason.SCRIPT_REQUIRED -> "Page needs JavaScript"
                FallbackReason.TOO_SHORT -> "Not enough readable text"
            })
        }
    }
}
