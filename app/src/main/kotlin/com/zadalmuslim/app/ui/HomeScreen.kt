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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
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
import com.zadalmuslim.core.minuteOfDay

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
        heroHeight = 262.dp,
        header = { scrolled -> HomeHeader(settings, today, if (scrolled) "${shown.arabic} ${left(shownAt - now).first}" else null) },
        actions = {
            NightButton()
            SettingsButton()
        },
        hero = { ClockCard(shown, shownAt, now, today, settings) },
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
                Tile(R.drawable.ic_quran_stand, "ورد القرآن", "${progress.pagesToday.size} من ${progress.goal} صفحات", Modifier.weight(1f)) {
                    nav.tab(Screen.QURAN)
                }
                Tile(R.drawable.ic_beads, "المسبحة", "${progress.tasbih.today} اليوم", Modifier.weight(1f)) {
                    nav.open(Screen.TASBIH)
                }
            }
            Gap(8.dp)
            Tile(R.drawable.ic_star, "متابعتي", "ورد القرآن والأذكار", Modifier.fillMaxWidth()) { nav.open(Screen.TRACK) }
            Gap(8.dp)
            val occasion = remember(today, settings.hijriShift) { nextOccasions(today, settings.hijriShift).firstOrNull() }
            Tile(
                R.drawable.ic_night_star, "المناسبات الدينية",
                occasion?.let { "${it.occasion.name} ${whenText(it.daysLeft)}" } ?: "مواعيد السنة الهجرية", Modifier.fillMaxWidth(),
            ) { nav.open(Screen.OCCASIONS) }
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

/**
 * The glass card at the top: the day and the date at the start, the time now large at the end, and under
 * them, in one line, what is left until the next prayer and when its adhan is.
 */
@Composable
private fun ClockCard(prayer: Prayer, at: Long, now: Long, today: CivilDate, settings: Settings) = Box(
    Modifier.fillMaxWidth().padding(top = 74.dp, start = 14.dp, end = 14.dp),
) {
    val zone = settings.home.zone
    val minute = minuteOfDay(now, zone)
    val (big, small) = left(at - now)
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(26.dp)).padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 6.dp)) {
                Text(Words.weekday(today), size = 17.sp, weight = FontWeight.SemiBold, maxLines = 1)
                Text(Words.civil(today), size = 14.sp, color = palette.muted, maxLines = 1)
            }
            Row(Modifier.clearAndSetSemantics { contentDescription = "الساعة ${Words.clock(minute, settings.clock24)}" }, verticalAlignment = Alignment.Bottom) {
                // As the time is written in Arabic: the digits, then ص or م at their left. The seconds follow smaller.
                val second = (now / 1000 % 60).toString().padStart(2, '0')
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            Words.bareClock(minute, settings.clock24), size = 56.sp.upTo(1.1f), weight = FontWeight.SemiBold, color = palette.accent,
                            lineHeight = 1.em, direction = TextDirection.Ltr, spacing = (-0.03).em, maxLines = 1,
                        )
                        Text(
                            ":$second", Modifier.padding(bottom = 7.dp), 24.sp.upTo(1.1f), FontWeight.Medium, palette.accent,
                            lineHeight = 1.em, direction = TextDirection.Ltr, maxLines = 1,
                        )
                    }
                }
                if (!settings.clock24) {
                    Text(if (minute < 720) "ص" else "م", Modifier.padding(start = 6.dp, bottom = 12.dp), 17.sp, FontWeight.Medium, palette.muted)
                }
            }
        }
        Gap(12.dp)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.tint).heightIn(min = 44.dp)
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(palette.accent))
            Text("متبقي على ${prayer.arabic}", size = 14.sp, weight = FontWeight.Medium, maxLines = 1)
            Text("$big:$small", size = 16.sp, weight = FontWeight.SemiBold, color = palette.accent, direction = TextDirection.Ltr, maxLines = 1)
            Box(Modifier.weight(1f))
            // On a narrow phone, or with large text, the time of the adhan gives way; the rows below have it.
            if (!isTight()) Text(
                (if (prayer == Prayer.SUNRISE) "الشروق " else "الأذان ") + Words.clock(at, zone, settings.clock24),
                size = 13.sp, color = palette.muted, maxLines = 1,
            )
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
    val color = if (chosen) palette.onButton else if (past) palette.muted else palette.ink
    val weight = if (chosen) FontWeight.SemiBold else FontWeight.Normal
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 50.dp)
            .then(if (chosen) Modifier.clip(shape).background(Brush.linearGradient(listOf(palette.button, palette.deep))) else Modifier.glass(shape)),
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
        Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row {
            Text("آيات اليوم", Modifier.weight(1f), 14.sp, FontWeight.SemiBold, palette.amber)
            Text("${i + 1} من ${verses.size}", size = 14.sp, weight = FontWeight.Medium, color = palette.amber)
        }
        Text(
            verses[i].text, Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
            22.sp, align = TextAlign.Center, lineHeight = 1.95.em, family = AmiriQuran,
        )
        StarRule()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).pressable("${verses[i].source}، افتحها في المصحف") { nav.open(Screen.QURAN, verses[i].page) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(R.drawable.ic_quran_stand, 20.dp, palette.amber)
                Text(verses[i].source, size = 14.sp, weight = FontWeight.Medium, color = palette.amber)
            }
            SoftButton("الآية التالية", { i = (i + 1) % verses.size }, size = 14.sp, background = palette.tint, color = palette.accent)
        }
    }
}

/** A line of gold with a small eight pointed star in the middle, between the verse and where it is from. */
@Composable
private fun StarRule() {
    val gold = palette.gold
    Canvas(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(12.dp).clearAndSetSemantics {}) {
        val c = center
        val r = 5.dp.toPx()
        val gap = r * 2.2f
        val w = size.width * 0.28f
        drawLine(gold.copy(alpha = 0.55f), Offset(c.x - gap - w, c.y), Offset(c.x - gap, c.y), 1.dp.toPx())
        drawLine(gold.copy(alpha = 0.55f), Offset(c.x + gap, c.y), Offset(c.x + gap + w, c.y), 1.dp.toPx())
        val star = Path()
        for (k in 0 until 16) {
            val rr = if (k % 2 == 0) r else r * 0.55f
            val a = Math.PI / 8 * k
            val x = c.x + rr * kotlin.math.sin(a).toFloat()
            val y = c.y - rr * kotlin.math.cos(a).toFloat()
            if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close()
        drawPath(star, gold)
    }
}

/** The tiles under the times, all in the style of the tasbih: glass, and the icon on a soft chip of the colour. */
@Composable
private fun Tile(icon: Int, title: String, about: String, modifier: Modifier, onClick: () -> Unit) = Row(
    modifier.heightIn(min = 86.dp).pressable(onClick = onClick).glass(RoundedCornerShape(20.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(
        Modifier.size(44.dp).background(palette.tint, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, 23.dp, palette.accent) }
    Column {
        Text(title, size = 15.sp, weight = FontWeight.SemiBold)
        Text(about, size = 13.sp, color = palette.muted)
    }
}

@Composable
fun RamadanLink(onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 68.dp).pressable(onClick = onClick).clip(RoundedCornerShape(20.dp))
        .background(Brush.linearGradient(listOf(palette.button, palette.deep))).padding(horizontal = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Icon(R.drawable.ic_lantern, 30.dp, palette.onButton)
    Text("إمساكية رمضان", Modifier.weight(1f), 16.sp, FontWeight.Medium, Color.White)
    Chevron(palette.onButton)
}
