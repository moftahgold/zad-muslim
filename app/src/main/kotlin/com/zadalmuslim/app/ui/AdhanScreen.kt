package com.zadalmuslim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.AdhanState
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.Prayer

private const val DUA =
    "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، " +
        "وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ"

@Composable
fun AdhanScreen(
    event: Event,
    state: AdhanState?,
    settings: Settings,
    onVolume: (Int) -> Unit,
    onStop: () -> Unit,
    onPlay: () -> Unit,
    onSnooze: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) {
    val prayer = event.prayer ?: Prayer.MAGHRIB
    val at = remember(event, settings) { settings.planner.times(event.date)[prayer] }
    val playing = state?.playing == true
    Box(Modifier.fillMaxSize().background(palette.ground)) {
        Box(Modifier.fillMaxSize().girih(fadeDown = true))
        // Leaves the words of the supplication in sight above the buttons.
        val small = isShort()
        val words = @Composable { modifier: Modifier, rings: Boolean ->
            BoxWithConstraints(modifier.widthIn(max = CONTENT_WIDTH)) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).fillMaxWidth().padding(horizontal = 10.dp),
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    Gap(10.dp)
                    Text("حان الآن موعد أذان", size = 18.sp)
                    Heading(prayer.arabic, Modifier, if (small) 54.sp else 72.sp)
                    Text(Words.clock(at, settings.home.zone, settings.clock24), size = 32.sp, weight = FontWeight.SemiBold, color = palette.amber, lineHeight = 1.3.em)
                    Text(settings.home.city, Modifier.padding(top = 2.dp))
                    Text(DUA, Modifier.padding(top = 18.dp), 21.sp, align = TextAlign.Center, lineHeight = 1.85.em, family = Naskh)
                    Text("يقال بعد الأذان، البخاري 614", Modifier.padding(top = 4.dp), 13.sp, color = palette.muted)
                    // Takes the room that the words leave, and goes when there is none.
                    if (rings) Rings(Modifier.weight(1f).padding(vertical = 10.dp))
                }
            }
        }
        val controls = @Composable { Controls(prayer, state, playing, settings, onVolume, onStop, onPlay, onSnooze, onOpenApp, onClose) }
        val room = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(14.dp)
        if (isLow()) {
            Row(room, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                words(Modifier.weight(1f), false)
                Box(Modifier.weight(1f).verticalScroll(rememberScrollState())) { controls() }
            }
        } else {
            Column(room, horizontalAlignment = Alignment.CenterHorizontally) {
                words(Modifier.weight(1f), true)
                controls()
            }
        }
    }
}

@Composable
private fun Rings(modifier: Modifier) {
    val gold = palette.gold
    Canvas(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        val unit = minOf(size.minDimension, 220.dp.toPx()) / 224f
        if (unit * 224f < 90.dp.toPx()) return@Canvas
        drawCircle(gold, 46 * unit)
        for ((radius, width, alpha) in RINGS) drawCircle(gold, radius * unit, alpha = alpha, style = Stroke(width * unit))
    }
}

private val RINGS = listOf(Triple(62f, 1.8f, 1f), Triple(76f, 1.2f, 0.7f), Triple(92f, 1f, 0.45f), Triple(110f, 1f, 0.28f))

@Composable
private fun Controls(
    prayer: Prayer,
    state: AdhanState?,
    playing: Boolean,
    settings: Settings,
    onVolume: (Int) -> Unit,
    onStop: () -> Unit,
    onPlay: () -> Unit,
    onSnooze: () -> Unit,
    onOpenApp: () -> Unit,
    onClose: () -> Unit,
) = Column(
    Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.sky)
        .border(1.dp, palette.line, RoundedCornerShape(14.dp)).padding(14.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val length = state?.length ?: 0
    Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            when {
                playing -> Sounds.name(Sounds.at(prayer, settings))
                state?.snoozedTo?.let { it > 0 } == true -> "سنذكّرك ${Words.clock(state.snoozedTo, settings.home.zone, settings.clock24)}"
                else -> "الأذان متوقف"
            },
            Modifier.weight(1f), weight = FontWeight.Medium, maxLines = 1,
        )
        if (length > 0) {
            Text("${clock(state?.elapsed ?: 0)} / ${clock(length)}", size = 14.sp, color = palette.muted, direction = TextDirection.Ltr)
        }
    }
    if (length > 0) ProgressLine((state?.elapsed ?: 0) / length.toFloat(), Modifier.padding(horizontal = 6.dp).height(4.dp), palette.gold)

    var volume by remember(state?.volume) { mutableIntStateOf(state?.volume ?: settings.volume) }
    val before = remember { intArrayOf(settings.volume.coerceAtLeast(5)) }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.ground).padding(start = 8.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RoundButton(
            if (volume > 0) R.drawable.ic_volume else R.drawable.ic_volume_off,
            if (volume > 0) "اكتم الصوت" else "أعد الصوت",
            {
                if (volume > 0) before[0] = volume
                volume = if (volume > 0) 0 else before[0]
                onVolume(volume)
            },
            background = palette.card, color = palette.accent, enabled = playing,
        )
        VolumeSlider(volume, { if (playing && it != volume) { volume = it; onVolume(it) } }, Modifier.weight(1f))
        Text("$volume%", Modifier.widthIn(min = 46.dp), 16.sp, FontWeight.SemiBold, align = TextAlign.Center, direction = TextDirection.Ltr)
    }
    MainButton(if (playing) "أوقف الأذان" else "شغّل الأذان", if (playing) onStop else onPlay, Modifier.fillMaxWidth(), 64.dp, 19.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (playing) {
            SoftButton("ذكّرني بعد 10 دقائق", onSnooze, Modifier.weight(1f), 54.dp, background = palette.ground)
        } else {
            SoftButton("أغلق", onClose, Modifier.weight(1f), 54.dp, background = palette.ground)
        }
        SoftButton("افتح التطبيق", onOpenApp, Modifier.weight(1f), 54.dp, background = palette.ground)
    }
}

private fun clock(millis: Int): String = "${millis / 60_000}:${(millis / 1000 % 60).toString().padStart(2, '0')}"
