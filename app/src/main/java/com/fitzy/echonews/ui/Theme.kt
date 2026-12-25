package com.fitzy.echonews.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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

/** SPEC F6-AC2 tokens. Fonts: Inter/Merriweather/JetBrains Mono are NOT bundled yet; platform sans/serif/mono are used. */
object Hud {
    val Obsidian = Color(0xFF0B0E14); val Panel = Color(0xFF121723); val Tile = Color(0xFF171D2B); val Line = Color(0xFF232B3D)
    val Fg = Color(0xFFE6EAF2); val Muted = Color(0xFF8A94A8)
    val Emerald = Color(0xFF10B981); val Cyan = Color(0xFF00F2FE); val Amber = Color(0xFFF59E0B)
    val OnEmerald = Color(0xFF04130D)
    val Ui = FontFamily.SansSerif; val Mono = FontFamily.Monospace; val Reader = FontFamily.Serif
}

@Composable
fun HudTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Hud.Emerald, onPrimary = Hud.OnEmerald, secondary = Hud.Cyan, background = Hud.Obsidian,
        surface = Hud.Panel, onBackground = Hud.Fg, onSurface = Hud.Fg, outline = Hud.Line),
    content = content,
)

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
            .border(1.dp, if (selected) accent else Hud.Line, shape).clickable(role = Role.Tab, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = if (selected) accent else Hud.Muted, fontFamily = Hud.Ui, fontSize = 13.sp) }
}
