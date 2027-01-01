package com.zadalmuslim.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Hijri

/** A day of the Hijri year that Muslims keep, with a line about it. [days] is how long it lasts. */
class Occasion(val name: String, val month: Int, val day: Int, val about: String, val days: Int = 1)

/** The religious occasions of the year, in the order of the Hijri calendar. */
val occasions = listOf(
    Occasion("رأس السنة الهجرية", 1, 1, "أول يوم من شهر محرم"),
    Occasion("يوم عاشوراء", 1, 10, "صيامه يكفّر السنة التي قبله، ويُستحب صيام يوم قبله"),
    Occasion("المولد النبوي", 3, 12, "ذكرى مولد النبي ﷺ"),
    Occasion("الإسراء والمعراج", 7, 27, "على المشهور من أقوال أهل العلم"),
    Occasion("بداية رمضان", 9, 1, "أول أيام الصيام"),
    Occasion("العشر الأواخر من رمضان", 9, 21, "فيها ليلة القدر، خير من ألف شهر", days = 10),
    Occasion("عيد الفطر", 10, 1, "أول يوم من شوال، ويحرم صيامه"),
    Occasion("العشر الأوائل من ذي الحجة", 12, 1, "أفضل أيام الدنيا", days = 10),
    Occasion("يوم عرفة", 12, 9, "صيامه يكفّر السنة التي قبله والتي بعده"),
    Occasion("عيد الأضحى", 12, 10, "يوم النحر، ويحرم صيامه"),
    Occasion("أيام التشريق", 12, 11, "أيام أكل وشرب وذكر لله", days = 3),
)

/** When an occasion falls next, from [today] on: the first day, and how many days until it. Zero while it lasts. */
class NextOccasion(val occasion: Occasion, val start: CivilDate, val hijriYear: Int, val daysLeft: Int)

fun nextOccasions(today: CivilDate, shift: Int): List<NextOccasion> {
    val year = Hijri.from(today, shift).year
    return occasions.mapNotNull { o ->
        listOf(year, year + 1).firstNotNullOfOrNull { y ->
            val start = try {
                Hijri.toCivil(y, o.month, o.day, shift)
            } catch (_: IllegalArgumentException) {
                return@firstNotNullOfOrNull null
            }
            val left = (start.epochDay - today.epochDay).toInt()
            if (left + o.days > 0) NextOccasion(o, start, y, left.coerceAtLeast(0)) else null
        }
    }.sortedBy { it.daysLeft }
}

/** "اليوم"، "غدًا"، "بعد 5 أيام" */
fun whenText(daysLeft: Int): String = when (daysLeft) {
    0 -> "اليوم"
    1 -> "غدًا"
    else -> "بعد " + Words.counted(daysLeft, "يوم", "يومين", "أيام", "يومًا")
}

@Composable
fun OccasionsScreen(settings: Settings) {
    val nav = LocalNav.current
    val now = rememberNow(60_000)
    val today = CivilDate.at(now, settings.home.zone)
    val list = remember(today, settings.hijriShift) { nextOccasions(today, settings.hijriShift) }
    val first = list.firstOrNull()

    Page("المناسبات الدينية", nav::back, 230.dp, hero = {
        if (first != null) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 74.dp).glass(RoundedCornerShape(26.dp))
                    .padding(horizontal = 18.dp, vertical = 16.dp)
                    .semantics(mergeDescendants = true) {},
            ) {
                Text("المناسبة القادمة", size = 14.sp, color = palette.muted)
                Text(first.occasion.name, size = 24.sp, weight = FontWeight.SemiBold, color = palette.accent, lineHeight = 1.3.em)
                Text(
                    "${whenText(first.daysLeft)}، ${Words.weekday(first.start)} ${Words.civil(first.start)}",
                    size = 15.sp, weight = FontWeight.Medium,
                )
            }
        }
    }) {
        section("list") {
            Card {
                list.forEachIndexed { i, next ->
                    OccasionRow(next, i == list.lastIndex)
                }
            }
            Gap(8.dp)
            Text(
                "التواريخ حسب تقويم أم القرى، وتتبع تعديل التاريخ الهجري في الإعدادات. قد تختلف بيوم حسب رؤية الهلال في بلدك.",
                Modifier.padding(horizontal = 6.dp), 13.sp, color = palette.muted,
            )
        }
    }
}

@Composable
private fun OccasionRow(next: NextOccasion, last: Boolean) = Column {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).background(palette.tint, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Icon(R.drawable.ic_night_star, 21.dp, palette.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(next.occasion.name, size = 16.sp, weight = FontWeight.SemiBold, lineHeight = 1.4.em)
            Text(
                "${next.occasion.day} ${Words.hijriMonth(next.occasion.month)} ${next.hijriYear}، ${Words.civil(next.start)}",
                size = 13.sp, color = palette.muted, lineHeight = 1.4.em,
            )
            Text(next.occasion.about, size = 13.sp, color = palette.muted, lineHeight = 1.4.em)
        }
        Text(whenText(next.daysLeft), size = 14.sp, weight = FontWeight.Medium, color = palette.accent, maxLines = 1)
    }
    if (!last) Line()
}
