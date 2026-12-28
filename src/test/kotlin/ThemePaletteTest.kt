import com.fitzy.echonews.ui.Palettes
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ThemePaletteTest {
    private fun lum(c: Long): Double {
        fun ch(shift: Int) = ((c shr shift and 0xFF) / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }
    private fun ratio(a: Long, b: Long) = (maxOf(lum(a), lum(b)) + 0.05) / (minOf(lum(a), lum(b)) + 0.05)

    @Test fun `the five picked themes are offered and an unknown id falls back to the first`() {
        assertEquals(listOf("bento", "command", "brief", "black", "atlas"), Palettes.all.map { it.id })
        assertEquals("bento", Palettes.byId("gone").id)
        assertEquals("atlas", Palettes.byId("atlas").id)
    }

    @Test fun `every theme is dark and its text is readable`() = Palettes.all.forEach { p ->
        assertTrue(lum(p.bg) < 0.05, "${p.id} background is not dark")
        for (surface in listOf(p.bg, p.panel, p.tile))
            for (text in listOf(p.fg, p.muted, p.accent, p.play, p.amber))
                assertTrue(ratio(text, surface) >= 4.5, "${p.id} $text on $surface is ${ratio(text, surface)}")
        assertTrue(ratio(p.onPlay, p.play) >= 4.5, "${p.id} play button label")
    }
}
