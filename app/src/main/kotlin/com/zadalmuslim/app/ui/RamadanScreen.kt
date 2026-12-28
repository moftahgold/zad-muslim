package com.zadalmuslim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Hijri
import com.zadalmuslim.core.Prayer
import com.zadalmuslim.core.minuteOfDay

@Composable
fun RamadanScreen(settings: Settings) {
    val nav = LocalNav.current
    val change = rememberChange()
    val now = rememberNow()
    val zone = settings.home.zone
    val today = CivilDate.at(now, zone)
    val planner = remember(settings) { settings.planner }
    val shift = settings.hijriShift
    val year = Hijri.ramadanYear(today, shift)
    val first = Hijri.toCivil(year, Hijri.RAMADAN, 1, shift)
    val length = Hijri.monthLength(year, Hijri.RAMADAN)
    val day = (today.epochDay - first.epochDay).toInt() + 1
    val fasting = day in 1..length
    var ten by rememberSaveable { mutableIntStateOf(if (fasting) ((day - 1) / 10).coerceAtMost(2) else 0) }
    fun bare(at: Long) = Words.bareClock(minuteOfDay(at, zone), settings.clock24)

    Page(if (fasting) "$day رمضان $year" else "إمساكية رمضان", nav::back, 350.dp, hero = {
        LanternArch()
        Column(Modifier.padding(start = 22.dp, end = 164.dp, top = 80.dp, bottom = 12.dp)) {
            if (fasting) {
                val iftar = planner.times(today)[Prayer.MAGHRIB]
                val fajr = planner.times(today)[Prayer.FAJR]
                val (name, at) = when {
                    now < fajr -> "الفجر" to fajr
                    now < iftar -> "الإفطار" to iftar
                    else -> "الفجر" to planner.times(today.plusDays(1))[Prayer.FAJR]
                }
                Text("متبقي على $name", size = 17.sp)
                val s = ((at - now) / 1000).coerceAtLeast(0)
                Text(
                    "${s / 3600}:${(s / 60 % 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}",
                    size = 44.sp, weight = FontWeight.Light, lineHeight = 1.3.em, direction = TextDirection.Ltr, maxLines = 1,
                )
                Text((if (name == "الإفطار") "أذان المغرب " else "أذان الفجر ") + Words.clock(at, zone, settings.clock24), size = 16.sp)
            } else {
                val left = 1 - day
                Text("متبقي على رمضان $year", size = 17.sp)
                Text("$left", size = 92.sp.upTo(1.3f), weight = FontWeight.Light, lineHeight = 1.em, maxLines = 1)
                // The digits have no part under the line, so the word moves up to them.
                Text(if (left % 100 in 3..10) "أيام" else "يومًا", Modifier.offset(y = (-24).dp), 17.sp)
            }
        }
    }) {
        section("top") {
            if (fasting && now >= planner.times(today)[Prayer.ASR]) {
                Card(color = palette.amberCard) {
                    Text("دعاء الإفطار", Modifier.padding(top = 12.dp), 14.sp, FontWeight.SemiBold, palette.amber)
                    Text(
                        "ذَهَبَ الظَّمَأُ وَابْتَلَّتِ العُرُوقُ، وَثَبَتَ الأَجْرُ إِنْ شَاءَ اللَّهُ",
                        Modifier.padding(top = 2.dp, bottom = 12.dp), 21.sp, lineHeight = 1.9.em, family = Naskh,
                    )
                }
                Gap(10.dp)
            }
            Card(color = palette.amberCard) {
                val alerts = settings.alerts
                Row(Modifier.fillMaxWidth().heightIn(min = 68.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(R.drawable.ic_alarm, 26.dp, palette.amber)
                    Column(Modifier.weight(1f)) {
                        Text("تنبيه السحور", size = 16.sp, weight = FontWeight.Medium)
                        Text("في رمضان، قبل الفجر ${if (alerts.suhoorBefore == 60) "بساعة" else "بـ${Words.minutes(alerts.suhoorBefore)}"}", size = 14.sp, color = palette.amber)
                    }
                    Switch(alerts.suhoor, "تنبيه السحور") { on -> change { it.copy(alerts = it.alerts.copy(suhoor = on)) } }
                }
            }
            Gap(12.dp)
            Switcher(listOf("العشر الأوائل", "الأواسط", "الأواخر"), ten, { ten = it }, background = palette.card, thumb = palette.thumb, onThumb = palette.accent)
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                Text("اليوم", Modifier.weight(1f).padding(start = 40.dp), 14.sp, FontWeight.Medium, palette.muted)
                Text("الفجر", Modifier.width(66.dp), 14.sp.upTo(1.3f), FontWeight.Medium, palette.muted, TextAlign.Center)
                Text("الإفطار", Modifier.width(66.dp), 14.sp.upTo(1.3f), FontWeight.Medium, palette.muted, TextAlign.Center)
            }
            for (n in ten * 10 + 1..minOf(ten * 10 + 10, length)) {
                val date = first.plusDays(n - 1)
                val times = remember(date, planner) { planner.times(date) }
                val isToday = n == day
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (isToday) palette.tint else if (n % 2 == 1) palette.card else Color.Transparent)
                        .heightIn(min = 52.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("$n", Modifier.width(40.dp), 17.sp, FontWeight.SemiBold, palette.accent)
                    Text("${Words.weekday(date)} ${Words.dayAndMonth(date)}", Modifier.weight(1f), 15.sp, if (isToday) FontWeight.SemiBold else FontWeight.Normal)
                    Text(bare(times[Prayer.FAJR]), Modifier.width(66.dp), 17.sp.upTo(1.3f), align = TextAlign.Center)
                    Text(bare(times[Prayer.MAGHRIB]), Modifier.width(66.dp), 17.sp.upTo(1.3f), FontWeight.SemiBold, palette.amber, TextAlign.Center)
                }
            }
            Text("الموعد متوقع بالحساب، ويثبت برؤية الهلال.", Modifier.fillMaxWidth().padding(top = 14.dp), 13.sp, color = palette.muted, align = TextAlign.Center)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.LanternArch() {
    val colors = palette
    Box(Modifier.matchParentSize()) {
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics {}) {
            val unit = density
            val top = size.height - 256f * unit
            withTransform({ translate(0f, top); scale(unit, unit, Offset.Zero) }) {
                drawArch(colors, Art.arch(18f, 4f, 134f, 280f), Art.arch(18f, 4f, 134f, 280f, 6f)) {
                    withTransform({ translate(18f, 40f); scale(0.57f, 0.57f, Offset.Zero) }) { drawMosque(colors, 0.95f) }
                    drawLine(colors.gold, Offset(70f, 0f), Offset(70f, 84f), 1.2f)
                    drawLine(colors.gold, Offset(104f, 0f), Offset(104f, 58f), 1.2f)
                    drawCircle(Color(0x33FFC56B), 30f, Offset(70f, 104f))
                    drawCircle(Color(0x33FFC56B), 24f, Offset(104f, 74f))
                }
            }
        }
        // Hung on the two lines above. Both sides are measured from the left, as the picture is.
        Lantern(34.dp, 70.dp, 256.dp - 104.dp)
        Lantern(27.dp, 104.dp, 256.dp - 73.dp)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.Lantern(size: androidx.compose.ui.unit.Dp, x: androidx.compose.ui.unit.Dp, up: androidx.compose.ui.unit.Dp) =
    Box(Modifier.align(androidx.compose.ui.AbsoluteAlignment.BottomLeft).padding(bottom = up - size / 2).padding(androidx.compose.foundation.layout.PaddingValues.Absolute(left = x - size / 2))) {
        Icon(R.drawable.ic_lantern, size, Color(0xFFD9922E))
    }
