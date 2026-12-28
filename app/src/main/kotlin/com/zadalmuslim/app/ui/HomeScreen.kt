package com.zadalmuslim.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.ProgressState
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Verses
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.DAY_MS
import com.zadalmuslim.core.Prayer

@Composable
fun HomeScreen(settings: Settings, progress: ProgressState, onBell: (Prayer) -> Unit) {
    val nav = LocalNav.current
    val now = rememberNow()
    val planner = remember(settings) { settings.planner }
    val zone = settings.home.zone
    val today = CivilDate.at(now, zone)
    val times = planner.times(today)
    val (next, nextAt) = planner.next(now)
    var picked by rememberSaveable { mutableStateOf<Prayer?>(null) }
    val shown = picked ?: next
    val shownAt = when {
        picked == null -> nextAt
        times[shown] > now -> times[shown]
        else -> planner.times(today.plusDays(1))[shown]
    }
    // From Isha to midnight the next prayer is tomorrow, and then no row of today is behind us any more.
    val tomorrow = nextAt >= planner.times(today.plusDays(1))[Prayer.FAJR]

    Page(
        title = "الصلاة",
        bottomBar = true,
        heroHeight = 276.dp,
        header = { scrolled -> HomeHeader(settings, today, if (scrolled) "${shown.arabic} ${left(shownAt - now).first}" else null) },
        actions = {
            NightButton()
            RoundButton(R.drawable.ic_settings, "الإعدادات", { nav.open(Screen.SETTINGS) })
        },
        hero = {
            ArchPicture(shown, Modifier.matchParentSize())
            Countdown(shown, shownAt, now, settings)
        },
    ) {
        section("times") {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                for (prayer in Prayer.entries) {
                    PrayerRow(
                        prayer = prayer,
                        time = Words.clock(times[prayer], zone, settings.clock24),
                        chosen = prayer == shown,
                        past = !tomorrow && times[prayer] < now,
                        bell = settings.alerts.bells[prayer.ordinal],
                        onPick = { picked = if (prayer == next) null else prayer },
                        onBell = { onBell(prayer) },
                    )
                }
            }
            Gap(8.dp)
            VerseCard(today)
            Gap(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(R.drawable.ic_quran_stand, "ورد القرآن", "${progress.pagesToday.size} من ${progress.goal} صفحات", true, Modifier.weight(1f)) {
                    nav.tab(Screen.QURAN)
                }
                Tile(R.drawable.ic_beads, "المسبحة", "${progress.tasbih.today} اليوم", false, Modifier.weight(1f)) {
                    nav.open(Screen.TASBIH)
                }
            }
            Gap(8.dp)
            Tile(R.drawable.ic_star, "متابعتي", "ورد القرآن والأذكار", true, Modifier.fillMaxWidth()) { nav.open(Screen.TRACK) }
            Gap(8.dp)
            RamadanLink { nav.open(Screen.RAMADAN) }
        }
    }
}

@Composable
private fun RowScope.HomeHeader(settings: Settings, today: CivilDate, note: String?) {
    val nav = LocalNav.current
    Row(
        Modifier.weight(1f).pressable("${settings.home.city}، غيّر المدينة") { nav.open(Screen.CITY) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(R.drawable.ic_pin, 20.dp)
        Column {
            Text(settings.home.city, size = 18.sp.upTo(1.2f), weight = FontWeight.SemiBold, lineHeight = 1.3.em, maxLines = 1)
            Text(note ?: Words.hijri(today, settings.hijriShift), size = 13.sp.upTo(1.2f), lineHeight = 1.4.em, maxLines = 1)
        }
    }
}

/** Hours and minutes large, seconds small. */
private fun left(millis: Long): Pair<String, String> {
    val seconds = (millis.coerceAtLeast(0) + 999) / 1000 % (DAY_MS / 1000)
    val two = { v: Long -> v.toString().padStart(2, '0') }
    return "${seconds / 3600}:${two(seconds / 60 % 60)}" to two(seconds % 60)
}

@Composable
private fun Countdown(prayer: Prayer, at: Long, now: Long, settings: Settings) = BoxWithConstraints(Modifier.padding(top = 72.dp)) {
    val (big, small) = left(at - now)
    // The arch keeps its place at the other side, so on narrow phones the number gives way.
    val room = maxWidth - 152.dp * artScale(maxWidth.value) - 30.dp
    val size = (room.value / 3.05f).coerceIn(44f, 74f)
    Column(Modifier.padding(start = 22.dp, end = 22.dp, bottom = 14.dp)) {
        Text("متبقي على ${prayer.arabic}", size = 21.sp, weight = FontWeight.Medium, maxLines = 1)
        Row(Modifier.clearAndSetSemantics { contentDescription = big }) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val fixed = with(density) { size.dp.toSp() }
            Text(small, Modifier.alignByBaseline().padding(end = 7.dp), fixed * 0.35f, direction = TextDirection.Ltr, lineHeight = 1.em)
            Text(big, Modifier.alignByBaseline(), size = fixed, weight = FontWeight.Light, lineHeight = 1.05.em, direction = TextDirection.Ltr, spacing = (-0.04).em, maxLines = 1)
        }
        Text(
            (if (prayer == Prayer.SUNRISE) "الشروق " else "الأذان ") + Words.clock(at, settings.home.zone, settings.clock24),
            size = 16.sp, weight = FontWeight.Medium,
        )
    }
}

private fun artScale(width: Float): Float = (width / 390f).coerceIn(0.78f, 1.25f)

/** The arch with the mosque, and the sun or moon where it stands at [prayer]. */
@Composable
private fun ArchPicture(prayer: Prayer, modifier: Modifier) {
    val spot by animateOffsetAsState(Art.sky[prayer.ordinal], tween(900), label = "sun")
    val colors = palette
    Canvas(modifier.clearAndSetSemantics {}) {
        val unit = artScale(size.width / density) * density
        // Stands on the sheet, whatever the height of the status bar.
        val top = size.height - 256f * unit
        withTransform({ translate(0f, top); scale(unit, unit, Offset.Zero) }) {
            drawArch(colors, Art.arch(22f, 72f, 130f, 240f), Art.arch(22f, 72f, 130f, 240f, 6f)) {
                withTransform({ translate(21f, 38f); scale(0.56f, 0.56f, Offset.Zero) }) {
                    withTransform({ translate(spot.x, spot.y) }) {
                        if (prayer == Prayer.ISHA) drawPath(Art.crescent, colors.gold) else drawCircle(colors.gold, 30f, Offset.Zero)
                    }
                    drawMosque(colors, Art.windowLight[prayer.ordinal])
                }
            }
        }
    }
}

internal fun DrawScope.drawArch(colors: Palette, outer: Path, inner: Path, picture: DrawScope.() -> Unit) {
    drawPath(outer, colors.ground)
    clipPath(outer) { picture() }
    drawPath(outer, colors.gold, style = Stroke(1.6f))
    drawPath(inner, colors.gold, alpha = 0.5f, style = Stroke(1f))
}

internal fun DrawScope.drawMosque(colors: Palette, light: Float) {
    drawPath(Art.farHill, colors.pattern, alpha = 0.3f)
    drawPath(Art.nearHill, colors.pattern, alpha = 0.45f)
    drawPath(Art.mosque, colors.dome)
    if (light > 0) drawPath(Art.lights, Color(0xFFEBCB8B), alpha = light)
    drawRect(colors.dome, Offset(-60f, 376f), Size(520f, 324f))
}

private val prayerIcons = listOf(
    R.drawable.ic_night_day, R.drawable.ic_sunrise, R.drawable.ic_sun, R.drawable.ic_cloud_sun, R.drawable.ic_sunset, R.drawable.ic_night_star,
)

@Composable
private fun PrayerRow(
    prayer: Prayer, time: String, chosen: Boolean, past: Boolean, bell: Boolean, onPick: () -> Unit, onBell: () -> Unit,
) {
    val ground by animateColorAsState(if (chosen) palette.button else palette.card, tween(200), label = "row")
    val color = if (chosen) Color.White else if (past) palette.muted else palette.ink
    val weight = if (chosen) FontWeight.SemiBold else FontWeight.Normal
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(ground),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).heightIn(min = 48.dp).pressable("${prayer.arabic} $time، اعرض المتبقي", onClick = onPick).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            Icon(prayerIcons[prayer.ordinal], 22.dp, if (chosen) palette.onButton else palette.gold)
            Text(prayer.arabic, Modifier.weight(1f), 17.sp, weight, if (chosen) palette.onButton else color, maxLines = 1)
            Text(time, size = 18.sp, weight = weight, color = color, maxLines = 1)
        }
        Box(
            Modifier.size(50.dp, 48.dp).pressable((if (bell) "أوقف" else "شغّل") + " تنبيه ${prayer.arabic}", onClick = onBell),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (bell) R.drawable.ic_bell else R.drawable.ic_bell_off, 21.dp, color.copy(alpha = if (bell) 1f else 0.65f))
        }
    }
}

@Composable
private fun VerseCard(today: CivilDate) {
    val nav = LocalNav.current
    val verses = remember(today) { Verses.of(today.epochDay) }
    var i by remember(today) { mutableIntStateOf(0) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.amberCard).padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row {
            Text("آيات اليوم", Modifier.weight(1f), 14.sp, FontWeight.SemiBold, palette.amber)
            Text("${i + 1} من ${verses.size}", size = 14.sp, weight = FontWeight.Medium, color = palette.amber)
        }
        Text(
            verses[i].text, Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
            22.sp, align = TextAlign.Center, lineHeight = 1.95.em, family = AmiriQuran,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).pressable("${verses[i].source}، افتحها في المصحف") { nav.open(Screen.QURAN, verses[i].page) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(R.drawable.ic_quran_stand, 20.dp, palette.amber)
                Text(verses[i].source, size = 14.sp, weight = FontWeight.Medium, color = palette.amber)
            }
            SoftButton("الآية التالية", { i = (i + 1) % verses.size }, size = 14.sp, background = palette.ground, color = palette.amber)
        }
    }
}

@Composable
private fun Tile(icon: Int, title: String, about: String, amber: Boolean, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.heightIn(min = 86.dp).pressable(onClick = onClick).clip(RoundedCornerShape(14.dp)).background(palette.card)
        .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(
        Modifier.size(44.dp).background(if (amber) palette.amberCard else palette.tint, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, 23.dp, if (amber) palette.amber else palette.accent) }
    Column {
        Text(title, size = 15.sp, weight = FontWeight.SemiBold)
        Text(about, size = 13.sp, color = palette.muted)
    }
}

@Composable
fun RamadanLink(onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 68.dp).pressable(onClick = onClick).clip(RoundedCornerShape(14.dp))
        .background(Color(0xFF113D3E)).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Icon(R.drawable.ic_lantern, 30.dp, Color(0xFFFFDDA0))
    Text("إمساكية رمضان", Modifier.weight(1f), 16.sp, FontWeight.Medium, Color.White)
    Chevron(Color.White)
}
