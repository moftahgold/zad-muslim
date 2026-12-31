package com.zadalmuslim.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Night

/** The colours of the approved design, for day and night. */
class Palette(
    val dark: Boolean,
    /** Top of a screen, behind the pattern. */
    val sky: Color,
    val pattern: Color,
    val gold: Color,
    /** Round buttons that lie on [sky]. */
    val pill: Color,
    val ground: Color,
    val ink: Color,
    val muted: Color,
    val line: Color,
    /** Cards and rows on [ground]. */
    val card: Color,
    /** The thumb of a switcher that lies on [card]. */
    val thumb: Color,
    val accent: Color,
    val tint: Color,
    val amber: Color,
    val amberCard: Color,
    /** The strongest button, and what is written on it. */
    val button: Color,
    val onButton: Color,
    val nav: Color,
    val dome: Color,
    val ringQuran: Color,
    val ringMorning: Color,
    val ringEvening: Color,
    val switchOn: Color,
    val switchOff: Color,
    val done: Color,
    /** Glass: its fill from the top corner to the bottom one, its rim, and the light on its upper edge. */
    val glassTop: Color = card,
    val glassBottom: Color = card,
    val glassEdge: Color = line,
    val glassLight: Color = Color.Transparent,
    /** The soft lights behind every screen, which the glass lets through. */
    val glows: List<Color> = emptyList(),
    /** The darker end of [button], for its gradient. */
    val deep: Color = button,
) {
    fun withGround(color: Color) = Palette(
        dark, sky, pattern, gold, pill, color, ink, muted, line, card, thumb, accent, tint, amber, amberCard, button, onButton, nav, dome,
        ringQuran, ringMorning, ringEvening, switchOn, switchOff, done, glassTop, glassBottom, glassEdge, glassLight, glows, deep,
    )
}

/** One colour of the app: its name, the colour itself, and the light that goes with it behind the glass. */
class Accent(val name: String, val color: Color, val glow: Color, val ground: Color)

/** The colours that the settings offer, the first being the one of the app. */
val accents = listOf(
    Accent("زمردي", Color(0xFF0E5A52), Color(0xFF9FD3C4), Color(0xFFEEF3F0)),
    Accent("لازوردي", Color(0xFF1D4E89), Color(0xFFA9C4EE), Color(0xFFEEF1F7)),
    Accent("فيروزي", Color(0xFF0A6772), Color(0xFF9EDDE3), Color(0xFFEEF5F5)),
    Accent("نعناعي", Color(0xFF22795D), Color(0xFFA8E3CB), Color(0xFFEEF6F2)),
    Accent("ليلكي", Color(0xFF66579A), Color(0xFFD3C8F0), Color(0xFFF3F1F8)),
    Accent("مرجاني", Color(0xFFB35A45), Color(0xFFF5CABD), Color(0xFFF8F2EF)),
    Accent("وردي", Color(0xFFB05A78), Color(0xFFF3C6D5), Color(0xFFF8F1F4)),
    Accent("سماوي", Color(0xFF2A7DA6), Color(0xFFA6D6EE), Color(0xFFEEF4F8)),
)

/** The soft gold of the patterns, the same for every colour, so that none of them gets loud. */
val PatternGold = Color(0xFFC9A45A)
private val NightGold = Color(0xFFD6BA84)

private fun mix(a: Color, b: Color, part: Float) = lerp(a, b, part)

/** By day the ground stays light whatever the colour; only the colour changes. */
fun dayPalette(accent: Accent): Palette {
    val main = accent.color
    val deep = mix(main, Color.Black, 0.28f)
    return Palette(
        dark = false,
        sky = accent.ground, pattern = PatternGold.copy(alpha = 0.16f), gold = PatternGold, pill = Color.White.copy(alpha = 0.66f),
        ground = accent.ground, ink = Color(0xFF0F2321), muted = Color(0xFF4E5F5B), line = Color(0x140F2321),
        card = Color.White.copy(alpha = 0.58f), thumb = Color.White, accent = main, tint = main.copy(alpha = 0.10f),
        amber = Color(0xFF8A6620), amberCard = Color.White.copy(alpha = 0.58f), button = main, onButton = Color(0xFFF6DFA6),
        nav = Color.White.copy(alpha = 0.70f), dome = main, ringQuran = Color(0xFFB58A35), ringMorning = main,
        ringEvening = Color(0xFF8A4B2E), switchOn = main, switchOff = Color(0xFF8E918A), done = main,
        glassTop = Color.White.copy(alpha = 0.66f), glassBottom = Color.White.copy(alpha = 0.34f),
        glassEdge = Color.White.copy(alpha = 0.95f), glassLight = Color.White,
        // White and a light grey stand where gold would tint the glass.
        glows = listOf(accent.glow, Color.White, accent.glow.copy(alpha = 0.8f), Color(0xFFE4E9EA), main.copy(alpha = 0.30f)),
        deep = deep,
    )
}

/** By night everything is quiet: a soft dark ground, a muted colour, dim gold and almost no glow. */
fun nightPalette(accent: Accent): Palette {
    val ground = Color(0xFF101415)
    val main = mix(accent.color, Color(0xFFC8CCC8), 0.55f)
    val button = mix(accent.color, ground, 0.35f)
    return Palette(
        dark = true,
        sky = ground, pattern = NightGold.copy(alpha = 0.05f), gold = NightGold, pill = Color.White.copy(alpha = 0.07f),
        ground = ground, ink = Color(0xFFE8E4DA), muted = Color(0xFF9CA5A1), line = Color.White.copy(alpha = 0.07f),
        card = Color.White.copy(alpha = 0.06f), thumb = Color(0xFF39413F), accent = main, tint = main.copy(alpha = 0.12f),
        amber = Color(0xFFCDB68A), amberCard = Color.White.copy(alpha = 0.06f), button = button, onButton = Color(0xFFE6D2A4),
        nav = Color(0xFF181D1E).copy(alpha = 0.92f), dome = main, ringQuran = Color(0xFFCDB68A), ringMorning = main,
        ringEvening = Color(0xFFC9957E), switchOn = main, switchOff = Color(0xFF4F5755), done = main,
        glassTop = Color.White.copy(alpha = 0.065f), glassBottom = Color.White.copy(alpha = 0.035f),
        glassEdge = Color.White.copy(alpha = 0.08f), glassLight = Color.White.copy(alpha = 0.06f),
        glows = listOf(mix(accent.color, ground, 0.6f), Color(0xFF1C2224), mix(accent.color, ground, 0.7f), Color(0xFF1C2224)),
        deep = mix(accent.color, ground, 0.55f),
    )
}

val DayPalette = dayPalette(accents[0])

val NightPalette = nightPalette(accents[0])

val LocalPalette = staticCompositionLocalOf { DayPalette }

val palette: Palette
    @Composable get() = LocalPalette.current

val Plex = FontFamily(
    Font(R.font.plex_light, FontWeight.Light),
    Font(R.font.plex_regular, FontWeight.Normal),
    Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_semibold, FontWeight.SemiBold),
    Font(R.font.plex_bold, FontWeight.Bold),
)
val Naskh = FontFamily(Font(R.font.naskh, FontWeight.Medium))
val AmiriQuran = FontFamily(Font(R.font.amiri_quran))

/** The fonts that the King Fahd Complex made for the text of each riwayah. They must stay as they are. */
val UthmanicHafs = FontFamily(Font(R.font.uthmanic_hafs))
val UthmanicQalun = FontFamily(Font(R.font.uthmanic_qalun))

@Composable
fun isNight(night: Night): Boolean = when (night) {
    Night.SYSTEM -> isSystemInDarkTheme()
    Night.LIGHT -> false
    Night.DARK -> true
}

/** Which of the patterns stands behind the clock and the screens. See [Patterns]. */
val LocalPattern = staticCompositionLocalOf { 0 }

/** The app is Arabic whatever the language of the phone, so it always runs from right to left. */
@Composable
fun ZadTheme(dark: Boolean, accent: Int = 0, pattern: Int = 0, content: @Composable () -> Unit) {
    val chosen = accents.getOrElse(accent) { accents[0] }
    val colors = remember(dark, chosen) { if (dark) nightPalette(chosen) else dayPalette(chosen) }
    CompositionLocalProvider(
        LocalPalette provides colors,
        LocalPattern provides pattern,
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTextSelectionColors provides TextSelectionColors(colors.gold, colors.gold.copy(alpha = 0.35f)),
        content = content,
    )
}
