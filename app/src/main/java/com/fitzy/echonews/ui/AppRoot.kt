package com.fitzy.echonews.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.fitzy.echonews.engine.news.OpmlFeed
import com.fitzy.echonews.engine.news.OpmlParser
import com.fitzy.echonews.engine.news.readCapped
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitzy.echonews.EchoNewsApp
import com.fitzy.echonews.components.reader.ArticleReader
import com.fitzy.echonews.engine.news.DefaultFeeds
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.news.customFeedUrl
import com.fitzy.echonews.engine.news.mergeRefresh
import com.fitzy.echonews.engine.summary.summaryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

private sealed interface Route {
    data object Home : Route
    data object Queue : Route
    data class Reader(val item: FeedItem, val web: Boolean, val summary: Boolean = false) : Route
}

private fun loadCustom(p: android.content.SharedPreferences): List<String> = runCatching {
    JSONArray(p.getString("custom_feeds", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } }
}.getOrDefault(emptyList())

@Composable
fun AppRoot(app: EchoNewsApp) {
    val c = app.controller
    val scope = rememberCoroutineScope()
    var route by remember { mutableStateOf<Route>(Route.Home) }
    var category by remember { mutableStateOf(DefaultFeeds.categories.first()) }
    var custom by remember { mutableStateOf(loadCustom(app.prefs)) }
    val items = remember { mutableStateMapOf<String, List<FeedItem>>() }
    val loading = remember { mutableStateMapOf<String, Boolean>() }
    val errors = remember { mutableStateMapOf<String, String>() }
    var banner by remember { mutableStateOf<String?>(null) }

    fun load(cat: String) {
        val urls = if (cat == "Custom") custom else listOfNotNull(DefaultFeeds.all.firstOrNull { it.category == cat }?.url)
        loading[cat] = true; errors.remove(cat)
        scope.launch {
            val results = withContext(Dispatchers.IO) { urls.map { async { app.aggregator.load(it) } }.awaitAll() }
            items[cat] = mergeRefresh(items[cat], results)
            if (urls.isNotEmpty() && results.all { it.isFailure }) errors[cat] = "Could not load feed: ${results.first().exceptionOrNull()?.message}"
            results.forEach { r -> r.exceptionOrNull()?.let { app.log.add { "Feed load failed: $it" } } }
            loading[cat] = false
        }
    }

    val context = LocalContext.current
    fun saveCustom(urls: List<String>) { custom = urls; app.prefs.edit().putString("custom_feeds", JSONArray(urls).toString()).apply() }
    val importOpml = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = context.contentResolver.openInputStream(uri)!!.use { readCapped(it, 5L * 1024 * 1024) }
                    OpmlParser.parse(bytes.decodeToString())
                }
            }
            result.onSuccess { r ->
                val new = r.feeds.map { it.url }.filterNot { it in custom }
                saveCustom(custom + new); items.remove("Custom"); load("Custom")
                banner = "${new.size} added, ${r.feeds.size - new.size} already here, ${r.invalid} invalid"
            }.onFailure { banner = "Import failed: ${it.message}" }
        }
    }
    val exportOpml = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/xml")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(OpmlParser.write(custom.map { u -> OpmlFeed(u, u) }).toByteArray()) } }.isSuccess
            }
            banner = if (ok) "Saved ${custom.size} feeds" else "Export failed"
        }
    }

    LaunchedEffect(category) { if (items[category] == null) load(category) }
    LaunchedEffect(Unit) {
        c.events.collect { ev -> banner = ev.message; ev.openWeb?.let { route = Route.Reader(it, true) } }
    }
    LaunchedEffect(banner) { if (banner != null) { delay(4000); banner = null } }
    BackHandler(enabled = route != Route.Home) { route = Route.Home }

    Column(Modifier.fillMaxSize().background(Hud.Obsidian).systemBarsPadding()) {
        if (route !is Route.Reader) Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("EchoNews", color = Hud.Fg, fontFamily = Hud.Head, fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.weight(1f))
            AppSettings(app)
            Box(Modifier.width(8.dp))
            ThemePicker(app.prefs)
        }
        Box(Modifier.weight(1f)) {
            when (val r = route) {
                Route.Home -> HomeScreen(category, { category = it }, items[category], loading[category] == true, errors[category], custom,
                    onRefresh = { load(category) },
                    onAddFeed = { t -> customFeedUrl(t)?.let { u ->
                        custom = (custom + u).distinct(); app.prefs.edit().putString("custom_feeds", JSONArray(custom).toString()).apply(); items.remove("Custom"); load("Custom"); true
                    } ?: false },
                    onRemoveFeed = { u -> custom = custom - u; app.prefs.edit().putString("custom_feeds", JSONArray(custom).toString()).apply(); load("Custom") },
                    onOpen = { route = Route.Reader(it, false) }, onPlay = { c.playNow(it) }, onAdd = { c.enqueue(it); banner = "Added to playlist" },
                    onSummary = { route = Route.Reader(it, false, summary = true) },
                    onImport = { importOpml.launch(arrayOf("*/*")) }, onExport = { exportOpml.launch("echonews.opml") })
                Route.Queue -> QueueScreen(c, app.prefs, onOpenWeb = { route = Route.Reader(it, true) }, onBack = { route = Route.Home })
                is Route.Reader -> ArticleReader(r.item, r.web, r.summary, app.loader, app.summarizer,
                    onPlaySummary = { c.playNow(summaryItem(r.item, it)) }, onPlay = { c.playNow(r.item) },
                    onAdd = { c.enqueue(r.item); banner = "Added to playlist" }, onBack = { route = Route.Home })
            }
        }
        banner?.let { Text(it, color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.background(Hud.Panel).padding(horizontal = 16.dp, vertical = 8.dp)) }
        PlayerBar(c, onOpenQueue = { route = Route.Queue })
    }
}
