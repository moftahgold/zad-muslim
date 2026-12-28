package com.zadalmuslim.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Chapter
import com.zadalmuslim.app.data.DayRecord
import com.zadalmuslim.app.data.ProgressState
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.CivilDate

@Composable
fun TrackScreen(settings: Settings, progress: ProgressState) {
    val nav = LocalNav.current
    val store = LocalContext.current.zad.progress
    val adhkar = rememberAdhkar() ?: return
    val read = progress.pagesToday.size
    val today = CivilDate.at(rememberNow(60_000), settings.home.zone)
    val record = progress.history[today.epochDay] ?: DayRecord()
    // A finished chapter stays finished for the day, also when it is read again.
    fun said(chapter: Chapter, finished: Boolean) = if (finished) chapter.items.size else progress.done(chapter)
    val morning = said(adhkar.morning, record.morning)
    val evening = said(adhkar.evening, record.evening)

    val tight = isTight()

    Page("متابعتي", nav::back, 276.dp, hero = {
        Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 74.dp, bottom = 22.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (tight) 14.dp else 20.dp),
        ) {
            Rings(
                listOf(
                    read / progress.goal.toFloat() to palette.ringQuran,
                    morning / adhkar.morning.items.size.toFloat() to palette.ringMorning,
                    evening / adhkar.evening.items.size.toFloat() to palette.ringEvening,
                ),
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading("يومك حتى الآن")
                Legend(if (tight) "الورد" else "ورد القرآن", "$read من ${progress.goal}", palette.ringQuran)
                Legend(if (tight) "الصباح" else "أذكار الصباح", "$morning من ${adhkar.morning.items.size}", palette.ringMorning)
                Legend(if (tight) "المساء" else "أذكار المساء", "$evening من ${adhkar.evening.items.size}", palette.ringEvening)
            }
        }
    }) {
        section("week") {
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Heading("هذا الأسبوع", Modifier.weight(1f))
                Box(Modifier.size(12.dp).background(palette.done, CircleShape))
                Text("اكتمل", size = 13.sp, color = palette.muted)
                Box(Modifier.padding(start = 6.dp).size(12.dp).border(3.dp, palette.gold, CircleShape))
                Text("لم يكتمل", size = 13.sp, color = palette.muted)
            }
            Week(progress, today)
            Gap(14.dp)
        }
        section("quran") {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.amberCard).padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(R.drawable.ic_quran_stand, 26.dp, palette.amber)
                    Column(Modifier.weight(1f)) {
                        Heading("ورد القرآن")
                        Text(if (read >= progress.goal) "أتممت ورد اليوم" else "قرأت $read من ${Words.counted(progress.goal, "صفحة", "صفحتين", "صفحات", "صفحة")}", color = palette.amber)
                    }
                    MainButton("قرأت صفحة", store::readPaperPage, height = 48.dp, size = 15.sp)
                }
                ProgressLine(read / progress.goal.toFloat(), Modifier.padding(top = 14.dp), palette.gold, palette.ground)
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("وردك كل يوم", Modifier.weight(1f), 15.sp, color = palette.amber)
                    Stepper(
                        "${progress.goal}", "أنقص الورد صفحة", "زد الورد صفحة",
                        { store.update { it.copy(goal = it.goal - 1) } }.takeIf { progress.goal > 1 },
                        { store.update { it.copy(goal = it.goal + 1) } }.takeIf { progress.goal < 60 },
                    )
                }
            }
            Gap(8.dp)
            if (tight) {
                ChapterTile(R.drawable.ic_sunrise, adhkar.morning, morning, true, Modifier.fillMaxWidth())
                Gap(8.dp)
                ChapterTile(R.drawable.ic_night_star, adhkar.evening, evening, false, Modifier.fillMaxWidth())
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChapterTile(R.drawable.ic_sunrise, adhkar.morning, morning, true, Modifier.weight(1f))
                    ChapterTile(R.drawable.ic_night_star, adhkar.evening, evening, false, Modifier.weight(1f))
                }
            }
            Gap(8.dp)
            RamadanLink { nav.open(Screen.RAMADAN) }
        }
    }
}

@Composable
private fun Rings(parts: List<Pair<Float, Color>>) {
    val shown = parts.mapIndexed { i, (part, color) ->
        val sweep by animateFloatAsState(part.coerceIn(0f, 1f), tween(700, i * 80), label = "ring")
        sweep to color
    }
    Canvas(Modifier.size(134.dp).clearAndSetSemantics {}) {
        val width = 14.dp.toPx()
        shown.forEachIndexed { i, (sweep, color) ->
            val inset = width / 2 + i * (width + 2.dp.toPx())
            val at = Offset(inset, inset)
            val area = Size(size.width - 2 * inset, size.height - 2 * inset)
            drawArc(color, 0f, 360f, false, at, area, alpha = 0.3f, style = Stroke(width))
            // Runs the way the text does.
            if (sweep > 0) drawArc(color, -90f, -360f * sweep, false, at, area, style = Stroke(width, cap = StrokeCap.Round))
        }
    }
}

@Composable
private fun Legend(name: String, value: String, color: Color) = Row(
    Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Box(Modifier.size(12.dp).background(color, CircleShape))
    Text(name, Modifier.weight(1f), 15.sp, maxLines = 1)
    Text(value, weight = FontWeight.SemiBold, size = 15.sp, maxLines = 1)
}

@Composable
private fun Week(progress: ProgressState, today: CivilDate) {
    val names = listOf("ورد القرآن", "أذكار الصباح", "أذكار المساء")
    val sinceSaturday = (today.dayOfWeek + 1) % 7
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.width(56.dp).padding(top = 8.dp).clearAndSetSemantics {}) {
            for (name in listOf("الورد", "الصباح", "المساء")) {
                Box(Modifier.height(48.dp), contentAlignment = Alignment.CenterStart) { Text(name, size = 13.sp.upTo(1.2f), color = palette.muted, maxLines = 1) }
            }
        }
        for (i in 0..6) {
            val date = today.plusDays(i - sinceSaturday)
            val record = progress.history[date.epochDay] ?: DayRecord()
            val done = listOf(record.pages >= progress.goal, record.morning, record.evening)
            val day = listOf("سبت", "أحد", "اثنين", "ثلاثاء", "أربعاء", "خميس", "جمعة")[i]
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (date == today) palette.tint else Color.Transparent)
                    .padding(vertical = 8.dp).clearAndSetSemantics {
                        contentDescription = if (date > today) "$day، لم يأت بعد" else
                            "$day، اكتمل: " + names.filterIndexed { n, _ -> done[n] }.joinToString("، ").ifEmpty { "لا شيء بعد" }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                for (n in 0..2) {
                    Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                        val dot = Modifier.size(26.dp)
                        when {
                            done[n] -> Box(dot.background(palette.done, CircleShape))
                            date > today -> Box(dot.background(palette.line, CircleShape))
                            date == today -> Box(dot.background(palette.ground, CircleShape))
                            else -> Box(dot.border(7.dp, palette.gold, CircleShape))
                        }
                    }
                }
                Text(day, size = 12.5.sp.upTo(1.1f), weight = if (date == today) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ChapterTile(icon: Int, chapter: Chapter, said: Int, amber: Boolean, modifier: Modifier) {
    val nav = LocalNav.current
    Row(
        modifier.heightIn(min = 76.dp).pressable { nav.open(Screen.READER, chapter.index) }.clip(RoundedCornerShape(12.dp)).background(palette.card).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(42.dp).background(if (amber) palette.amberCard else palette.tint, CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, 21.dp, if (amber) palette.amber else palette.accent)
        }
        Column {
            Text(chapter.title, weight = FontWeight.SemiBold, maxLines = 1)
            Text(
                when (said) {
                    0 -> "لم تبدأ بعد"
                    chapter.items.size -> "أتممتها"
                    else -> "بقي ${chapter.items.size - said}"
                },
                size = 13.sp, color = palette.muted,
            )
        }
    }
}
