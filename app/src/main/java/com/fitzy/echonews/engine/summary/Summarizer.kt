package com.fitzy.echonews.engine.summary

import com.fitzy.echonews.components.reader.Loaded
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.news.readCapped
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

/**
 * Reads an article and asks Claude for its summary. Summaries are kept until the app closes, and the request
 * runs in [scope], so leaving the screen and coming back does not pay for it twice. Call on [scope]'s thread.
 */
class Summarizer(
    private val scope: CoroutineScope,
    private val load: suspend (FeedItem) -> Loaded,
    private val key: () -> String?,
    private val model: () -> SummaryModel,
    private val post: suspend (Map<String, String>, String) -> Pair<Int, String> = ::postToClaude,
) {
    private val cache = HashMap<String, Deferred<Result<String>>>()

    suspend fun summarize(item: FeedItem): Result<String> {
        val apiKey = key() ?: return Result.failure(IllegalStateException("Add your Claude API key in Settings to use summaries."))
        val chosen = model()
        val id = "${chosen.id} ${item.guid}"
        val job = cache.getOrPut(id) {
            scope.async {
                try {
                    when (val page = load(item)) {
                        is Loaded.FullWeb -> error("No article text to summarize: ${page.reason}")
                        is Loaded.Article -> {
                            val (code, body) = post(SummaryApi.headers(apiKey, chosen), SummaryApi.body(chosen, page.article.title, page.article.text))
                            Result.success(SummaryApi.parse(code, body))
                        }
                    }
                } catch (c: CancellationException) { throw c } catch (t: Throwable) { Result.failure(t) }
            }
        }
        return job.await().also { if (it.isFailure && cache[id] === job) cache.remove(id) }
    }
}

private suspend fun postToClaude(headers: Map<String, String>, body: String): Pair<Int, String> = withContext(Dispatchers.IO) {
    val c = URI(SummaryApi.URL).toURL().openConnection() as HttpURLConnection
    try {
        c.requestMethod = "POST"; c.doOutput = true; c.instanceFollowRedirects = false
        c.connectTimeout = 10_000; c.readTimeout = 120_000
        headers.forEach { (name, value) -> c.setRequestProperty(name, value) }
        c.outputStream.use { it.write(body.toByteArray()) }
        val code = c.responseCode
        val stream = if (code < 400) c.inputStream else c.errorStream
        code to (stream?.use { readCapped(it, 2L * 1024 * 1024).decodeToString() } ?: "")
    } finally { c.disconnect() }
}
