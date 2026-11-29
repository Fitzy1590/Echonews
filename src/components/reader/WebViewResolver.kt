package components.reader

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import engine.diag.Diag
import engine.news.isPublisherUrl
import engine.news.jsStringResult
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed interface WebOutcome {
    data class Page(val url: String, val html: String) : WebOutcome
    data class Fail(val reason: String) : WebOutcome
}

private fun hostOf(u: String?) = runCatching { java.net.URI(u ?: "").host }.getOrNull() ?: "?"

/**
 * Opens a Google News link in an off-screen WebView, lets Google's own page redirect to the publisher,
 * then returns the publisher URL and its rendered HTML. No token decoding. Call on the main thread.
 * The WebView is given a real size and resumed: a zero-size detached WebView can stall page scripts.
 */
class WebViewResolver(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun resolve(url: String, timeoutMs: Long = 15_000): WebOutcome {
        var last = "none"; var lastErr = ""
        Diag.log("web", "resolve start ${hostOf(url)}")
        val r = withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine<WebOutcome> { cont ->
                val web = WebView(context)
                var done = false
                fun finish(o: WebOutcome) {
                    if (done) return
                    done = true; web.stopLoading(); web.destroy()
                    if (cont.isActive) cont.resume(o)
                }
                web.settings.apply {
                    javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = false; allowContentAccess = false
                    mediaPlaybackRequiresUserGesture = true
                }
                web.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY))
                web.layout(0, 0, 1080, 1920); web.onResume(); web.resumeTimers()
                web.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https" && request.url.scheme != "http"
                    override fun onPageStarted(view: WebView, u: String, favicon: android.graphics.Bitmap?) { last = hostOf(u); Diag.log("web", "started $last") }
                    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                        if (request.isForMainFrame) { lastErr = "${error.errorCode} ${error.description}"; Diag.log("web", "main-frame error $lastErr (${hostOf(request.url.toString())})") }
                    }
                    override fun onPageFinished(view: WebView, finished: String) {
                        Diag.log("web", "finished ${hostOf(finished)} publisher=${isPublisherUrl(finished)}")
                        if (done || !isPublisherUrl(finished)) return
                        main.postDelayed({
                            if (!done) view.evaluateJavascript("document.documentElement.outerHTML") { raw ->
                                val h = jsStringResult(raw)
                                Diag.log("web", "dom chars=${h?.length ?: -1}")
                                finish(if (h != null) WebOutcome.Page(finished, h) else WebOutcome.Fail("page text unreadable (${hostOf(finished)})"))
                            }
                        }, 1500)
                    }
                }
                cont.invokeOnCancellation { main.post { if (!done) { done = true; web.stopLoading(); web.destroy() } } }
                web.loadUrl(url)
            }
        }
        val out = r ?: WebOutcome.Fail("timed out after ${timeoutMs / 1000}s, last page: $last" + if (lastErr.isNotEmpty()) ", error: $lastErr" else "")
        Diag.log("web", "outcome ${out::class.simpleName} ${(out as? WebOutcome.Fail)?.reason ?: ""}")
        return out
    }
}
