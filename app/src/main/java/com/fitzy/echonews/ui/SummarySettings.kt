package com.fitzy.echonews.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitzy.echonews.EchoNewsApp
import com.fitzy.echonews.engine.summary.SummaryModel

/** Playback speed, and the key and model for AI summaries. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SummarySettings(app: EchoNewsApp) {
    val speed by app.controller.speed.collectAsStateWithLifecycle()
    var saved by remember { mutableStateOf(app.prefs.contains("claude_key")) }
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(SummaryModel.byId(app.prefs.getString("summary_model", null))) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Playback speed (stories and summaries)", fontSize = 13.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SPEEDS.forEach { s -> HudChip(speedLabel(s), speed == s, { app.controller.setSpeed(s) }, Hud.Amber) }
        }
        Text("AI summaries send the article text to Anthropic and are billed to your API key.", fontSize = 13.sp)
        if (saved) HudButton("Remove API key", { app.prefs.edit().remove("claude_key").apply(); saved = false })
        else {
            TextField(key, { key = it }, singleLine = true, placeholder = { Text("Claude API key") }, visualTransformation = PasswordVisualTransformation())
            HudButton("Save key", {
                if (key.isNotBlank()) { app.prefs.edit().putString("claude_key", key.trim()).apply(); key = ""; saved = true }
            })
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryModel.entries.forEach { m ->
                HudChip(m.label, m == model, { model = m; app.prefs.edit().putString("summary_model", m.id).apply() }, Hud.Cyan)
            }
        }
    }
}
