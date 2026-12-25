package com.fitzy.echonews.ui

import androidx.compose.foundation.border
import com.fitzy.echonews.R
import androidx.compose.ui.text.font.Font
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import android.content.SharedPreferences
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.background

private class Fonts(val ui: FontFamily, val head: FontFamily)

private val Inter = FontFamily(Font(R.font.inter_regular), Font(R.font.inter_semibold, FontWeight.SemiBold))
private val Archivo = FontFamily(Font(R.font.archivo_regular), Font(R.font.archivo_extrabold, FontWeight.ExtraBold))
private val Hanken = FontFamily(Font(R.font.hanken_regular), Font(R.font.hanken_bold, FontWeight.Bold))
private val fonts = mapOf(
    "bento" to Fonts(Inter, FontFamily(Font(R.font.jakarta_bold, FontWeight.Bold))),
    "command" to Fonts(Inter, Inter),
    "brief" to Fonts(Inter, FontFamily(Font(R.font.playfair_bold, FontWeight.Bold))),
    "black" to Fonts(Archivo, Archivo),
    "atlas" to Fonts(Hanken, Hanken),
)

/** Tokens of the chosen theme (F6-AC5). Reading them in a composable redraws it when the theme changes.
 *  Emerald is the play colour and Cyan the active-item accent, whatever hue the theme gives them. */
object Hud {
    var palette by mutableStateOf(Palettes.all.first())
    val Obsidian get() = Color(palette.bg); val Panel get() = Color(palette.panel); val Tile get() = Color(palette.tile)
    val Line get() = Color(palette.line); val Fg get() = Color(palette.fg); val Muted get() = Color(palette.muted)
    val Emerald get() = Color(palette.play); val Cyan get() = Color(palette.accent); val Amber get() = Color(palette.amber)
    val OnEmerald get() = Color(palette.onPlay)
    val Ui get() = fonts.getValue(palette.id).ui; val Head get() = fonts.getValue(palette.id).head
    val Mono = FontFamily(Font(R.font.jetbrains_mono)); val Reader = FontFamily.Serif

    fun select(prefs: SharedPreferences, id: String) { palette = Palettes.byId(id); prefs.edit().putString("theme", palette.id).apply() }
}

@Composable
fun HudTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Hud.Emerald, onPrimary = Hud.OnEmerald, secondary = Hud.Cyan, background = Hud.Obsidian,
        surface = Hud.Panel, onBackground = Hud.Fg, onSurface = Hud.Fg, outline = Hud.Line),
    content = content,
)

/** Header button that opens the list of themes. */
@Composable
fun ThemePicker(prefs: SharedPreferences) {
    var open by remember { mutableStateOf(false) }
    HudButton("Theme", { open = true })
    if (open) AlertDialog(onDismissRequest = { open = false },
        title = { Text("Theme") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Palettes.all.forEach { p -> HudChip(p.label, p.id == Hud.palette.id, { Hud.select(prefs, p.id) }, Hud.Cyan) }
        } },
        confirmButton = { HudButton("Done", { open = false }, primary = true) })
}

/** 44dp-minimum touch target button (F6-AC1). */
@Composable
fun HudButton(label: String, onClick: () -> Unit, primary: Boolean = false, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier.heightIn(min = 44.dp).defaultMinSize(minWidth = 44.dp).clip(shape)
            .then(if (primary) Modifier.background(Hud.Emerald) else Modifier.border(1.dp, Hud.Line, shape))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (primary) Hud.OnEmerald else Hud.Fg, fontFamily = Hud.Ui, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) }
}

@Composable
fun HudChip(label: String, selected: Boolean, onClick: () -> Unit, accent: Color = Hud.Fg) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        Modifier.heightIn(min = 44.dp).defaultMinSize(minWidth = 44.dp).clip(shape)
            .border(1.dp, if (selected) accent else Hud.Line, shape).selectable(selected = selected, role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) accent else Hud.Muted, fontFamily = Hud.Ui, fontSize = 13.sp) }
}
