package com.fitzy.echonews.components.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitzy.echonews.engine.news.FeedItem
import com.fitzy.echonews.engine.summary.Summarizer
import com.fitzy.echonews.ui.Hud
import com.fitzy.echonews.ui.HudButton

/** The AI summary of one story, with one tap to hear it. */
@Composable
fun SummaryView(item: FeedItem, summarizer: Summarizer, onPlay: (String) -> Unit) {
    var attempt by remember(item.guid) { mutableIntStateOf(0) }
    var result by remember(item.guid) { mutableStateOf<Result<String>?>(null) }
    LaunchedEffect(item.guid, attempt) { result = null; result = summarizer.summarize(item) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(item.title, color = Hud.Fg, fontFamily = Hud.Head, fontSize = 20.sp)
        val r = result
        val text = r?.getOrNull()
        when {
            r == null -> Text("Summarizing…", color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp)
            text == null -> {
                Text(r.exceptionOrNull()?.message ?: "Could not summarize", color = Hud.Amber, fontFamily = Hud.Mono, fontSize = 12.sp)
                HudButton("Try again", { attempt++ })
            }
            else -> {
                HudButton("Play summary", { onPlay(text) }, primary = true)
                SelectionContainer { Text(text, color = Hud.Fg, fontFamily = Hud.Reader, fontSize = 17.sp, lineHeight = 28.sp) }
                Text("Written by AI. Check important details against the article.", color = Hud.Muted, fontFamily = Hud.Mono, fontSize = 12.sp)
            }
        }
    }
}
