package com.fitzy.echonews.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitzy.echonews.engine.news.DefaultFeeds
import com.fitzy.echonews.engine.news.FeedItem

private fun age(ms: Long?): String {
    if (ms == null) return ""
    val m = (System.currentTimeMillis() - ms) / 60_000
    return when { m < 1 -> "now"; m < 60 -> "${m}m"; m < 1440 -> "${m / 60}h"; else -> "${m / 1440}d" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    category: String, onCategory: (String) -> Unit, items: List<FeedItem>?, loading: Boolean, error: String?,
    customFeeds: List<String>, onRefresh: () -> Unit, onAddFeed: (String) -> Boolean, onRemoveFeed: (String) -> Unit,
    onOpen: (FeedItem) -> Unit, onPlay: (FeedItem) -> Unit, onAdd: (FeedItem) -> Unit, onSummary: (FeedItem) -> Unit,
    onImport: () -> Unit, onExport: () -> Unit, modifier: Modifier = Modifier,
) {
    var dialog by remember { mutableStateOf(false) }
    Column(modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DefaultFeeds.categories) { HudChip(it, it == category, { onCategory(it) }, Hud.Emerald) }
        }
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Refresh", onRefresh)
            if (category == "Custom") {
                HudButton("Add feed", { dialog = true }); HudButton("Import", onImport); HudButton("Export", onExport)
            }
            Box(Modifier.weight(1f))
            if (loading) Text("loading…", color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.padding(top = 16.dp))
        }
        if (error != null) Text(error, color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (category == "Custom") items(customFeeds, key = { it }) { url ->
                Row(Modifier.fillMaxWidth().border(1.dp, Hud.Line, RoundedCornerShape(4.dp)).padding(start = 16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text(url, color = Hud.Muted, fontFamily = Hud.Mono, fontSize = 11.sp, maxLines = 2, modifier = Modifier.weight(1f))
                    HudButton("Remove", { onRemoveFeed(url) })
                }
            }
            if (category == "Custom" && customFeeds.isEmpty()) item { Text("Add an RSS/Atom https URL, or type a topic to follow it on Google News.", color = Hud.Muted, fontFamily = Hud.Ui, fontSize = 14.sp) }
            items(items ?: emptyList(), key = { it.guid }) { s ->
                Column(
                    Modifier.fillMaxWidth().background(Hud.Tile, RoundedCornerShape(4.dp)).border(1.dp, Hud.Line, RoundedCornerShape(4.dp))
                        .clickable { onOpen(s) }.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(s.title, color = Hud.Fg, fontFamily = Hud.Head, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 16.sp, maxLines = 4)
                    Text(listOfNotNull(s.sourceName, age(s.publishedAt).ifEmpty { null }).joinToString(" · "), color = Hud.Muted, fontFamily = Hud.Mono, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        HudButton("Play Story", { onPlay(s) }, primary = true)
                        HudButton("AI Summary", { onSummary(s) })
                        HudButton("Add to Playlist", { onAdd(s) })
                    }
                }
            }
        }
    }
    if (dialog) {
        var text by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { dialog = false },
            title = { Text("Add feed") },
            text = { TextField(text, { text = it }, singleLine = true, placeholder = { Text("https://… or a topic") }) },
            confirmButton = { HudButton("Add", { if (onAddFeed(text)) dialog = false }, primary = true) },
            dismissButton = { HudButton("Cancel", { dialog = false }) })
    }
}
