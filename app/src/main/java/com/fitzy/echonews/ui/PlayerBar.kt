package com.fitzy.echonews.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitzy.echonews.engine.audio.PlaylistController

internal val SPEEDS = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f)

internal fun speedLabel(speed: Float) = "%.2fx".format(speed).replace(".00x", ".0x").replace(Regex("(\\.\\d)0x"), "$1x")

@Composable
fun PlayerBar(c: PlaylistController, onOpenQueue: () -> Unit, modifier: Modifier = Modifier) {
    val entries by c.entries.collectAsStateWithLifecycle()
    val nowId by c.nowPlayingId.collectAsStateWithLifecycle()
    val playing by c.isPlaying.collectAsStateWithLifecycle()
    val progress by c.progress.collectAsStateWithLifecycle()
    val part by c.partLabel.collectAsStateWithLifecycle()
    val speed by c.speed.collectAsStateWithLifecycle()
    val sleep by c.sleepLabel.collectAsStateWithLifecycle()
    val now = entries.firstOrNull { it.id == nowId }
    val pending = entries.count { it.state.name != "PLAYED" } // skipped and failed stories stay visible

    val undo by c.undo.collectAsStateWithLifecycle()
    var showUndo by remember { mutableStateOf(false) }
    LaunchedEffect(undo?.serial) { showUndo = undo != null; delay(8000); showUndo = false }

    Column(modifier.fillMaxWidth().background(Hud.Panel).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        undo?.takeIf { showUndo }?.let { u ->
            val s = u.jump.positionMs / 1000
            HudChip("Undo jump, back to %d:%02d".format(s / 60, s % 60), true, { c.undoJump() }, Hud.Cyan)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(now?.item?.title ?: "Nothing playing", color = if (now != null) Hud.Cyan else Hud.Muted, fontFamily = Hud.Ui, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(part, color = Hud.Muted, fontFamily = Hud.Mono, fontSize = 12.sp)
        }
        var drag by remember { mutableStateOf<Float?>(null) }
        Slider(value = drag ?: progress, onValueChange = { drag = it }, enabled = now != null,
            onValueChangeFinished = { drag?.let { c.seekFraction(it) }; drag = null },
            colors = SliderDefaults.colors(thumbColor = Hud.Amber, activeTrackColor = Hud.Amber, inactiveTrackColor = Hud.Line),
            modifier = Modifier.semantics { contentDescription = "Position in story" })
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlyphButton("Previous story", false, { c.previousStory() }) { stepGlyph(it, forward = false) }
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(Hud.Emerald)
                    .clickable(role = Role.Button, onClick = { c.togglePlayPause() }).semantics { contentDescription = if (playing) "Pause" else "Play" },
                contentAlignment = Alignment.Center,
            ) { Canvas(Modifier.size(20.dp)) { if (playing) pauseGlyph(Hud.OnEmerald) else playGlyph(Hud.OnEmerald) } }
            GlyphButton("Next story", false, { c.nextStory() }) { stepGlyph(it, forward = true) }
            Box(Modifier.weight(1f))
            HudChip(speedLabel(speed), false, {
                c.setSpeed(SPEEDS[(SPEEDS.indexOfFirst { it >= speed - 0.01f }.let { if (it < 0) 0 else it } + 1) % SPEEDS.size])
            }, Hud.Amber)
            HudChip(sleep?.let { "sleep $it" } ?: "sleep", sleep != null, {
                when (sleep) { null -> c.startSleepTimer(15); "15m" -> c.startSleepTimer(30); "30m" -> c.startSleepTimer(60)
                    "60m" -> c.sleepAtEndOfStory(); else -> c.clearSleep() }
            }, Hud.Amber)
            HudChip("queue $pending", false, onOpenQueue, Hud.Cyan)
        }
    }
}

@Composable
private fun GlyphButton(desc: String, selected: Boolean, onClick: () -> Unit, draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit) {
    Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = desc }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(18.dp)) { draw(if (selected) Hud.Cyan else Hud.Fg) }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.playGlyph(c: Color) =
    drawPath(Path().apply { moveTo(size.width * .15f, 0f); lineTo(size.width, size.height / 2); lineTo(size.width * .15f, size.height); close() }, c)
private fun androidx.compose.ui.graphics.drawscope.DrawScope.pauseGlyph(c: Color) {
    drawRect(c, Offset(size.width * .1f, 0f), Size(size.width * .3f, size.height)); drawRect(c, Offset(size.width * .6f, 0f), Size(size.width * .3f, size.height))
}
private fun androidx.compose.ui.graphics.drawscope.DrawScope.stepGlyph(c: Color, forward: Boolean) {
    val w = size.width; val h = size.height
    val tri = Path().apply { if (forward) { moveTo(0f, 0f); lineTo(w * .8f, h / 2); lineTo(0f, h) } else { moveTo(w, 0f); lineTo(w * .2f, h / 2); lineTo(w, h) }; close() }
    drawPath(tri, c); drawRect(c, Offset(if (forward) w * .85f else 0f, 0f), Size(w * .15f, h))
}
