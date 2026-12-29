package com.fitzy.echonews.components.reader

import android.annotation.SuppressLint
import android.webkit.WebView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.fitzy.echonews.ui.Hud
import com.fitzy.echonews.ui.HudButton
import com.fitzy.echonews.ui.HudChip
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.news.AdBlocker
import com.fitzy.echonews.engine.summary.Summarizer

private fun css(argb: Long) = "#%06X".format(argb and 0xFFFFFF)

private fun page(body: String) = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src https:; style-src 'unsafe-inline'">
<style>body{background:${css(Hud.palette.bg)};color:${css(Hud.palette.fg)};font-family:Merriweather,Georgia,serif;line-height:1.75;font-size:17px;margin:0;padding:16px}
h1{font-size:1.4em;line-height:1.3}img{display:block;width:100%;height:auto;border-radius:8px;margin:16px 0}</style></head><body>$body</body></html>"""

/** Clean Reader (JS disabled, text-only HTML) with a one-tap Full Web toggle (SPEC F2). */
@Composable
fun ArticleReader(
    item: FeedItem, startInWeb: Boolean, startInSummary: Boolean, loader: ArticleLoader, summarizer: Summarizer,
    onPlaySummary: (String) -> Unit, onPlay: () -> Unit, onAdd: () -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier,
) {
    var loaded by remember(item.guid) { mutableStateOf<Loaded?>(null) }
    var web by remember(item.guid) { mutableStateOf(startInWeb) }
    var summary by remember(item.guid) { mutableStateOf(startInSummary) }
    LaunchedEffect(item.guid) { loaded = loader.load(item) }
    val l = loaded
    val fallback = l as? Loaded.FullWeb
    val showWeb = !summary && (web || fallback != null)
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Back", onBack)
            HudChip("Clean", !showWeb && !summary, { summary = false; if (fallback == null) web = false }, Hud.Emerald)
            HudChip("Web", showWeb, { summary = false; web = true }, Hud.Emerald)
            HudChip("AI Summary", summary, { summary = true }, Hud.Emerald)
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Play Story", onPlay, primary = true)
            HudButton("Add to Playlist", onAdd)
        }
        if (!summary) when {
            l == null && !startInWeb -> Text("Loading article…", color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
            fallback != null -> Text("Reader unavailable: ${fallback.reason}. Showing the original page.", color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
            l is Loaded.Article && l.article.byline != null -> Text(l.article.byline!!, color = Hud.Muted, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        }
        Box(Modifier.fillMaxSize()) {
            when {
                summary -> SummaryView(item, summarizer, onPlaySummary)
                showWeb -> FullWebView((l as? Loaded.Article)?.url ?: fallback?.url ?: item.link)
                l is Loaded.Article -> CleanWebView(page(l.article.html))
            }
        }
    }
}

@Composable
private fun CleanWebView(html: String) = AndroidView(factory = { ctx ->
    WebView(ctx).apply {
        settings.javaScriptEnabled = false; settings.allowFileAccess = false; settings.allowContentAccess = false
        setBackgroundColor(Hud.palette.bg.toInt())
    }
}, onRelease = { it.destroy() }, update = { v -> if (v.tag != html) { v.tag = html; v.loadDataWithBaseURL(null, html, "text/html", "utf-8", null) } }, modifier = Modifier.fillMaxSize())

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun FullWebView(url: String) = AndroidView(factory = { ctx ->
    WebView(ctx).apply {
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.allowFileAccess = false; settings.allowContentAccess = false
        setBackgroundColor(Hud.palette.bg.toInt())
        webViewClient = object : AdBlockingClient() {
            override fun onPageFinished(view: WebView, url: String) = view.evaluateJavascript(
                "(function(){var s=document.createElement('style');s.textContent='${AdBlocker.HIDE_CSS}';document.head.appendChild(s)})()", null)
        }
    }
}, onRelease = { it.destroy() }, update = { v -> if (v.tag != url) { v.tag = url; v.loadUrl(url) } }, modifier = Modifier.fillMaxSize())
