package com.fitzy.echonews.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.content.SharedPreferences
import com.fitzy.echonews.engine.audio.voiceStudioUrl
import com.fitzy.echonews.engine.audio.PlaylistController
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.queue.EntryState

@Composable
fun QueueScreen(c: PlaylistController, prefs: SharedPreferences, onOpenWeb: (FeedItem) -> Unit, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val entries by c.entries.collectAsStateWithLifecycle()
    val nowId by c.nowPlayingId.collectAsStateWithLifecycle()
    var confirmClear by remember { mutableStateOf(false) }
    if (confirmClear) AlertDialog(onDismissRequest = { confirmClear = false },
        title = { Text("Clear the whole queue?") },
        text = { Text("This removes every story and its saved audio.") },
        confirmButton = { HudButton("Clear all", { confirmClear = false; c.clear() }, primary = true) },
        dismissButton = { HudButton("Cancel", { confirmClear = false }) })
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudButton("Back", onBack)
            Box(Modifier.weight(1f))
            if (entries.isNotEmpty()) HudButton("Clear all", { confirmClear = true })
        }
        VoiceSettings(prefs)
        if (entries.isEmpty()) Text("Queue is empty. Tap Add on any story.", color = Hud.Muted, fontFamily = Hud.Ui, fontSize = 14.sp)
        val listState = rememberLazyListState()
        LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(entries, key = { it.id }) { e ->
                val active = e.id == nowId
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(4.dp)).background(if (active) Hud.Cyan.copy(alpha = .07f) else Hud.Tile)) {
                    Box(Modifier.width(3.dp).fillMaxHeight().background(if (active) Hud.Cyan else Color.Transparent))
                    DragHandle(c, e.id, listState)
                    Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

/** Voice clarity (F9-AC7) and the optional VoiceStudio address (F4-AC3, AC4). Applies to audio made from now on. */
@Composable
private fun VoiceSettings(prefs: SharedPreferences) {
    var clarity by remember { mutableStateOf(prefs.getBoolean("clarity", true)) }
    var url by remember { mutableStateOf(prefs.getString("voice_url", null)) }
    var dialog by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        HudChip("Clarity " + if (clarity) "on" else "off", clarity, { clarity = !clarity; prefs.edit().putBoolean("clarity", clarity).apply() }, Hud.Amber)
        HudChip(if (url == null) "Voice: System" else "Voice: VoiceStudio", url != null, { dialog = true }, Hud.Cyan)
    }
    if (dialog) {
        var text by remember { mutableStateOf(url ?: "http://localhost:3900") }
        fun save(value: String?) { url = value; prefs.edit().putString("voice_url", value).apply(); dialog = false }
        AlertDialog(onDismissRequest = { dialog = false },
            title = { Text("VoiceStudio server") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Article text is sent to this address. localhost means this phone; other computers need https.")
                TextField(text, { text = it }, singleLine = true)
            } },
            confirmButton = { HudButton("Use", { voiceStudioUrl(text)?.let { save(it) } }, primary = true) },
            dismissButton = { HudButton("Use System voice", { save(null) }) })
    }
}

/** 48dp grip: drag past half a row to swap. Screen readers get Move up and Move down instead. */
@Composable
private fun DragHandle(c: PlaylistController, id: String, listState: LazyListState) {
    fun step(by: Int): Boolean {
        val at = c.entries.value.indexOfFirst { it.id == id }
        if (at < 0 || at + by !in c.entries.value.indices) return false
        c.move(id, at + by)
        return true
    }
    Box(
        Modifier.width(48.dp).fillMaxHeight().semantics {
            contentDescription = "Reorder story"
            customActions = listOf(CustomAccessibilityAction("Move up") { step(-1) }, CustomAccessibilityAction("Move down") { step(1) })
        }.pointerInput(id) {
            var dragged = 0f
            detectDragGestures(onDragStart = { dragged = 0f }) { change, amount ->
                change.consume()
                dragged += amount.y
                val height = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == id }?.size ?: return@detectDragGestures
                if (dragged > height / 2f && step(1)) dragged -= height
                else if (dragged < -height / 2f && step(-1)) dragged += height
            }
        },
        contentAlignment = Alignment.Center,
    ) { Text("≡", color = Hud.Muted, fontSize = 24.sp) }
}

private fun label(s: EntryState) = when (s) {
    EntryState.QUEUED -> "queued"; EntryState.PREPARING -> "synthesizing"; EntryState.READY -> "ready"
    EntryState.PLAYED -> "played"; EntryState.NEEDS_WEB -> "needs full web"; EntryState.FAILED -> "failed"
}
private fun stateColor(s: EntryState) = when (s) {
    EntryState.READY -> Hud.Emerald; EntryState.PREPARING -> Hud.Amber; EntryState.FAILED, EntryState.NEEDS_WEB -> Hud.Amber; else -> Hud.Muted
}
