package components.reader

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import engine.news.isPublisherUrl
import engine.news.jsStringResult
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Opens a Google News link in an off-screen WebView, lets Google's own page redirect to the publisher,
 * then returns (publisherUrl, renderedHtml). No token decoding. Call on the main thread.
 */
class WebViewResolver(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun resolve(url: String, timeoutMs: Long = 25_000): Pair<String, String>? = withTimeoutOrNull(timeoutMs) {
        suspendCancellableCoroutine { cont ->
            val web = WebView(context)
            var done = false
            fun finish(r: Pair<String, String>?) {
                if (done) return
                done = true
                web.stopLoading(); web.destroy()
                if (cont.isActive) cont.resume(r)
            }
            web.settings.apply {
                javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = false; allowContentAccess = false
                loadsImagesAutomatically = false; blockNetworkImage = true; mediaPlaybackRequiresUserGesture = true
            }
            web.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https" && request.url.scheme != "http"
                override fun onPageFinished(view: WebView, finished: String) {
                    if (done || !isPublisherUrl(finished)) return
                    // give client-side rendering a moment, then read the DOM
                    main.postDelayed({
                        if (!done) view.evaluateJavascript("document.documentElement.outerHTML") { raw -> finish(jsStringResult(raw)?.let { finished to it }) }
                    }, 1500)
                }
            }
            cont.invokeOnCancellation { main.post { if (!done) { done = true; web.stopLoading(); web.destroy() } } }
            web.loadUrl(url)
        }
    }
}
