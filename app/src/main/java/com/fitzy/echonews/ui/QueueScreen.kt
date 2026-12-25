package com.fitzy.echonews.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitzy.echonews.engine.audio.PlaylistController
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.queue.EntryState

@Composable
fun QueueScreen(c: PlaylistController, onOpenWeb: (FeedItem) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val entries by c.entries.collectAsStateWithLifecycle()
    val nowId by c.nowPlayingId.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Back", onBack)
            Box(Modifier.weight(1f))
            if (entries.isNotEmpty()) HudButton("Clear all", { c.clear() })
        }
        if (entries.isEmpty()) Text("Queue is empty. Tap Add on any story.", color = Hud.Muted, fontFamily = Hud.Ui, fontSize = 14.sp)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { e ->
                val active = e.id == nowId
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(4.dp)).background(if (active) Color(0x1200F2FE) else Hud.Tile)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(if (active) Hud.Cyan else Color.Transparent))
                    Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(e.item.title, color = if (active) Hud.Cyan else Hud.Fg, fontFamily = Hud.Ui, fontSize = 14.sp, maxLines = 3)
                        Text(label(e.state) + (e.detail?.let { " · $it" } ?: ""), color = stateColor(e.state), fontFamily = Hud.Mono, fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (e.state == EntryState.NEEDS_WEB) HudButton("Open in Full Web", { onOpenWeb(e.item) })
                            if (e.state == EntryState.FAILED) HudButton("Retry", { c.retry(e.id) })
                            HudButton("Remove", { c.remove(e.id) })
                        }
                    }
                }
            }
        }
    }
}

private fun label(s: EntryState) = when (s) {
    EntryState.QUEUED -> "queued"; EntryState.PREPARING -> "synthesizing"; EntryState.READY -> "ready"
    EntryState.PLAYED -> "played"; EntryState.NEEDS_WEB -> "needs full web"; EntryState.FAILED -> "failed"
}
private fun stateColor(s: EntryState) = when (s) {
    EntryState.READY -> Hud.Emerald; EntryState.PREPARING -> Hud.Amber; EntryState.FAILED, EntryState.NEEDS_WEB -> Hud.Amber; else -> Hud.Muted
}
