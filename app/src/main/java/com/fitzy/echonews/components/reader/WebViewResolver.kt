package com.fitzy.echonews.components.reader

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import com.fitzy.echonews.engine.news.AdBlocker
import com.fitzy.echonews.engine.news.isPublisherUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONTokener
import kotlin.coroutines.resume

/** WebView client that answers ad and tracker requests with an empty body. */
open class AdBlockingClient : WebViewClient() {
    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
        if (!request.isForMainFrame && AdBlocker.isBlocked(request.url.host))
            WebResourceResponse("text/plain", "utf-8", "".byteInputStream()) else null
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
}

/**
 * Loads a link in an off-screen WebView, follows the page's own redirects (Google News has no HTTP redirect),
 * and returns the publisher URL with its rendered HTML. No token decoding. Null on timeout.
 */
class WebViewResolver(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())

    private suspend fun snapshot(w: WebView): Rendered? {
        val url = w.url?.takeIf { isPublisherUrl(it) } ?: return null
        return withTimeoutOrNull(5_000) {
            suspendCancellableCoroutine { cont ->
                w.evaluateJavascript("document.documentElement.outerHTML") { raw ->
                    val html = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                    if (cont.isActive) cont.resume(html?.let { Rendered(url, it) })
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun render(url: String): Rendered? = withContext(Dispatchers.Main) {
        var web: WebView? = null
        try {
            withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine<Rendered?> { cont ->
                    val w = WebView(context).also { web = it }
                    w.settings.apply {
                        javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = false; allowContentAccess = false
                        mediaPlaybackRequiresUserGesture = true
                    }
                    // A zero-size detached WebView can stall page scripts.
                    w.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY))
                    w.layout(0, 0, 1080, 1920); w.onResume(); w.resumeTimers()
                    w.webViewClient = object : AdBlockingClient() {
                        override fun onPageFinished(view: WebView, finished: String) {
                            if (!isPublisherUrl(finished)) return
                            main.postDelayed({
                                if (cont.isActive) view.evaluateJavascript("document.documentElement.outerHTML") { raw ->
                                    // evaluateJavascript returns a JSON-encoded string, or "null"
                                    val html = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull()
                                    if (cont.isActive) cont.resume(html?.let { Rendered(finished, it) })
                                }
                            }, 1500)
                        }
                    }
                    w.loadUrl(url)
                }
            } ?: web?.let { snapshot(it) } // ad-heavy pages may never report "finished"; read what has loaded
        } finally {
            web?.let { it.stopLoading(); it.destroy() } // a late callback sees cont inactive
        }
    }
}
