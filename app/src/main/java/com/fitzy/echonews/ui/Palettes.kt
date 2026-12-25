package com.fitzy.echonews.ui

/** One selectable theme's colours as ARGB. Android-free so the JVM tests can check contrast (F6-AC4, AC5). */
data class Palette(
    val id: String, val label: String, val bg: Long, val panel: Long, val tile: Long, val line: Long,
    val fg: Long, val muted: Long, val accent: Long, val play: Long, val onPlay: Long, val amber: Long = 0xFFF59E0B,
)

object Palettes {
    val all = listOf(
        Palette("bento", "Bento grid", 0xFF0C1222, 0xFF111A30, 0xFF16203A, 0xFF34477A, 0xFFEAF0FF, 0xFF9FADCC, 0xFF7DA2FF, 0xFF7DA2FF, 0xFF07102A),
        Palette("command", "Command list", 0xFF0F1012, 0xFF15171A, 0xFF181A1E, 0xFF3B4252, 0xFFECECEF, 0xFF9A9CA4, 0xFF8AB4F8, 0xFFECECEF, 0xFF0F1012),
        Palette("brief", "Daily brief", 0xFF14100F, 0xFF1A1514, 0xFF1E1816, 0xFF332A27, 0xFFF3EBE2, 0xFFAB9F95, 0xFFE8684A, 0xFFE8684A, 0xFF1C0A05),
        Palette("black", "Pure black", 0xFF000000, 0xFF0A0A0A, 0xFF111111, 0xFF2A2A2A, 0xFFFFFFFF, 0xFF9B9B9B, 0xFFFFFFFF, 0xFFFFFFFF, 0xFF000000),
        Palette("atlas", "Atlas", 0xFF0A2540, 0xFF0E2D4E, 0xFF11355A, 0xFF27527C, 0xFFFFFFFF, 0xFF9FC4E4, 0xFFFF8FAF, 0xFFFF8FAF, 0xFF33000F),
    )
    fun byId(id: String?) = all.firstOrNull { it.id == id } ?: all.first()
}
