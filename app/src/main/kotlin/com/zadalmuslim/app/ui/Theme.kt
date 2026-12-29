package com.zadalmuslim.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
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
) {
    fun withGround(color: Color) = Palette(
        dark, sky, pattern, gold, pill, color, ink, muted, line, card, thumb, accent, tint, amber, amberCard, button, onButton, nav, dome,
        ringQuran, ringMorning, ringEvening, switchOn, switchOff, done,
    )
}

val DayPalette = Palette(
    dark = false,
    sky = Color(0xFFF1EDE4), pattern = Color(0xFFC9B585), gold = Color(0xFFC3A05E), pill = Color(0xFFFBFAF6),
    ground = Color(0xFFFBFAF6), ink = Color(0xFF15201F), muted = Color(0xFF5C625D), line = Color(0xFFE3DCCD),
    card = Color(0xFFF1EDE4), thumb = Color.White, accent = Color(0xFF113D3E), tint = Color(0xFFE5E4D8),
    amber = Color(0xFF785A19), amberCard = Color(0xFFF3E8CF), button = Color(0xFF113D3E), onButton = Color(0xFFEBCB8B),
    nav = Color(0xFFFBFAF6), dome = Color(0xFF113D3E), ringQuran = Color(0xFFB58A35), ringMorning = Color(0xFF113D3E),
    ringEvening = Color(0xFF8A4B2E), switchOn = Color(0xFF113D3E), switchOff = Color(0xFF8E918A), done = Color(0xFF113D3E),
)

val NightPalette = Palette(
    dark = true,
    sky = Color(0xFF102A2B), pattern = Color(0xFF3F6462), gold = Color(0xFFC3A05E), pill = Color(0xFF1D3C3D),
    ground = Color(0xFF0B1A1B), ink = Color(0xFFF1EEE4), muted = Color(0xFFAFBCB5), line = Color(0xFF26403F),
    card = Color(0xFF142D2E), thumb = Color(0xFF2B4F4F), accent = Color(0xFFE3C383), tint = Color(0xFF23403F),
    amber = Color(0xFFE3C383), amberCard = Color(0xFF2E3324), button = Color(0xFF1F5B5A), onButton = Color(0xFFF3D9A4),
    nav = Color(0xFF0E2122), dome = Color(0xFF3E7A76), ringQuran = Color(0xFFE3C383), ringMorning = Color(0xFF7FC0B5),
    ringEvening = Color(0xFFE2A184), switchOn = Color(0xFF3E9489), switchOff = Color(0xFF4F6A69), done = Color(0xFF7FC0B5),
)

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

/** The app is Arabic whatever the language of the phone, so it always runs from right to left. */
@Composable
fun ZadTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) NightPalette else DayPalette
    CompositionLocalProvider(
        LocalPalette provides colors,
        LocalLayoutDirection provides LayoutDirection.Rtl,
        LocalTextSelectionColors provides TextSelectionColors(colors.gold, colors.gold.copy(alpha = 0.35f)),
        content = content,
    )
}
