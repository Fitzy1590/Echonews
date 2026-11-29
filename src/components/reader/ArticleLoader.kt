package components.reader

import engine.news.ArticleExtractor
import engine.news.Extraction
import engine.news.FallbackReason
import engine.news.FeedItem
import engine.news.PublisherResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URI

sealed interface Loaded {
    data class Article(val url: String, val article: Extraction.Ok) : Loaded
    /** Clean extraction impossible; show the original page. [url] is the best page to show. */
    data class FullWeb(val url: String, val reason: String) : Loaded
}

/**
 * Google News item -> publisher page -> clean article, or a Full Web fallback.
 * Resolution order for Google links: (1) off-screen WebView follows Google's redirect (reliable), (2) publisher RSS title match.
 */
class ArticleLoader(
    private val get: (String) -> String,
    private val webFetch: (suspend (String) -> Pair<String, String>?)? = null,
) {
    private val resolver = PublisherResolver { u -> runCatching { get(u) }.getOrNull() }

    suspend fun load(item: FeedItem): Loaded {
        val google = runCatching { URI(item.link).host == "news.google.com" }.getOrDefault(false)
        var url: String? = if (google) null else item.link
        var html: String? = null
        if (google) {
            webFetch?.let { f -> withContext(Dispatchers.Main) { f(item.link) } }?.let { (u, h) -> url = u; html = h }
            if (url == null) url = withContext(Dispatchers.IO) { resolver.resolve(item) }
        }
        val target = url ?: return Loaded.FullWeb(item.link, "Could not open the publisher page")
        val page = html ?: withContext(Dispatchers.IO) { runCatching { get(target) }.getOrNull() }
            ?: return Loaded.FullWeb(target, "Could not download the article")
        return withContext(Dispatchers.Default) {
            when (val ex = ArticleExtractor.extract(page)) {
                is Extraction.Ok -> Loaded.Article(target, ex)
                is Extraction.NeedsFullWeb -> Loaded.FullWeb(target, when (ex.reason) {
                    FallbackReason.PAYWALL -> "Paywalled article"
                    FallbackReason.SCRIPT_REQUIRED -> "Page needs JavaScript"
                    FallbackReason.TOO_SHORT -> "Not enough readable text"
                })
            }
        }
    }
}
