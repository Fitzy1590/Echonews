package components.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.echonews.EchoNewsApp
import components.reader.ArticleReader
import engine.news.DefaultFeeds
import engine.news.FeedItem
import engine.news.customFeedUrl
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

private sealed interface Route {
    data object Home : Route
    data object Queue : Route
    data class Reader(val item: FeedItem, val web: Boolean) : Route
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
    var updateDialog by remember { mutableStateOf(false) }
    var diagDialog by remember { mutableStateOf(false) }
    val queueNow by c.entries.collectAsStateWithLifecycle()

    fun load(cat: String) {
        val urls = if (cat == "Custom") custom else listOfNotNull(DefaultFeeds.all.firstOrNull { it.category == cat }?.url)
        loading[cat] = true; errors.remove(cat)
        scope.launch {
            val results = withContext(Dispatchers.IO) { urls.map { app.aggregator.load(it) } }
            val merged = results.flatMap { it.getOrDefault(emptyList()) }.distinctBy { it.guid }.sortedByDescending { it.publishedAt ?: 0L }
            items[cat] = merged
            if (urls.isNotEmpty() && results.all { it.isFailure }) errors[cat] = "Could not load feed: ${results.first().exceptionOrNull()?.message}"
            loading[cat] = false
        }
    }

    LaunchedEffect(category) { if (items[category] == null) load(category) }
    LaunchedEffect(Unit) {
        c.events.collect { ev -> banner = ev.message; ev.openWeb?.let { route = Route.Reader(it, true) } }
    }
    LaunchedEffect(banner) { if (banner != null) { delay(4000); banner = null } }
    BackHandler(enabled = route != Route.Home) { route = Route.Home }

    if (updateDialog) UpdateDialog(app.updater, onDiagnostics = { updateDialog = false; diagDialog = true }) { updateDialog = false }
    if (diagDialog) DiagDialog(app.prefs, header = {
        "EchoNews v${app.updater.installed}\nQueue: " + queueNow.joinToString("; ") { "${it.state} '${it.item.title.take(40)}' ${it.detail ?: ""}" }
    }) { diagDialog = false }
    Column(Modifier.fillMaxSize().background(Hud.Obsidian).systemBarsPadding()) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("EchoNews", color = Hud.Fg, fontFamily = Hud.Ui, fontSize = 20.sp, modifier = Modifier.weight(1f))
            Text("v${app.updater.installed}", color = Hud.Muted, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
            HudChip("Updates", false, { updateDialog = true }, Hud.Cyan)
        }
        Box(Modifier.weight(1f)) {
            when (val r = route) {
                Route.Home -> HomeScreen(category, { category = it }, items[category], loading[category] == true, errors[category], custom,
                    onRefresh = { load(category) },
                    onAddFeed = { t -> customFeedUrl(t)?.let { u ->
                        custom = (custom + u).distinct(); app.prefs.edit().putString("custom_feeds", JSONArray(custom).toString()).apply(); items.remove("Custom"); load("Custom"); true
                    } ?: false },
                    onRemoveFeed = { u -> custom = custom - u; app.prefs.edit().putString("custom_feeds", JSONArray(custom).toString()).apply(); load("Custom") },
                    onOpen = { route = Route.Reader(it, false) }, onPlay = { c.playNow(it); banner = "Preparing story… this can take 10-30 s" }, onAdd = { c.enqueue(it); banner = "Added to playlist" })
                Route.Queue -> QueueScreen(c, onOpenWeb = { route = Route.Reader(it, true) }, onBack = { route = Route.Home })
                is Route.Reader -> ArticleReader(r.item, r.web, app.loader, onPlay = { c.playNow(r.item); banner = "Preparing story… this can take 10-30 s" },
                    onAdd = { c.enqueue(r.item); banner = "Added to playlist" }, onBack = { route = Route.Home })
            }
        }
        banner?.let { Text(it, color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.background(Hud.Panel).padding(horizontal = 16.dp, vertical = 8.dp)) }
        PlayerBar(c, onOpenQueue = { route = Route.Queue })
    }
}
