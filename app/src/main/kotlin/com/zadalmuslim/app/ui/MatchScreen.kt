package com.zadalmuslim.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Prayer
import com.zadalmuslim.core.minuteOfDay

/** Sets each time to the calendar of the user's mosque. The difference is kept and used every day. */
@Composable
fun MatchScreen(settings: Settings) {
    val nav = LocalNav.current
    val change = rememberChange()
    val zone = settings.home.zone
    val plain = remember(settings) {
        settings.copy(adjustments = List(Prayer.entries.size) { 0 }).planner.times(CivilDate.at(System.currentTimeMillis(), zone))
    }
    var draft by rememberSaveable { mutableStateOf(settings.adjustments) }
    fun clock(at: Long) = Words.bareClock(minuteOfDay(at, zone), settings.clock24)

    Page("مطابقة مسجدك", nav::back, 160.dp, actions = {}, footer = {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton("احفظ المطابقة", {
                change { it.copy(adjustments = draft) }
                nav.back()
            }, Modifier.weight(1.8f))
            SoftButton("أعد إلى الحساب", { draft = List(draft.size) { 0 } }, Modifier.weight(1f), 56.dp, enabled = draft.any { it != 0 })
        }
    }) {
        section("match") {
            val tight = isTight()
            Text("افتح تقويم مسجدك، واضبط كل صلاة على الوقت المكتوب فيه. يحفظ التطبيق الفرق ويطبّقه كل يوم.", Modifier.padding(horizontal = 4.dp))
            Gap(12.dp)
            Card {
                for (prayer in Prayer.entries) {
                    val i = prayer.ordinal
                    val by = draft[i]
                    fun move(step: Int) {
                        draft = draft.mapIndexed { j, old -> if (j == i) old + step else old }
                    }
                    val counted = "الحساب ${clock(plain[prayer])}"
                    if (tight) {
                        Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(prayer.arabic, Modifier.weight(1f), 16.sp, FontWeight.Medium)
                            Text(counted, size = 13.sp, color = palette.muted)
                        }
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 70.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (!tight) {
                            Column(Modifier.weight(1f)) {
                                Text(prayer.arabic, size = 16.sp, weight = FontWeight.Medium)
                                Text(counted, size = 13.sp, color = palette.muted)
                            }
                        }
                        StepButton(R.drawable.ic_minus, "${prayer.arabic}: أبكر دقيقة", { move(-1) }.takeIf { by > -30 })
                        Column(if (tight) Modifier.weight(1f) else Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(clock(plain[prayer] + by * MINUTE_MS), size = 19.sp, weight = FontWeight.SemiBold)
                            Text(
                                if (by == 0) "مطابق" else (if (by > 0) "بعده بـ" else "قبله بـ") + short(kotlin.math.abs(by)),
                                size = 12.5.sp, weight = if (by == 0) FontWeight.Normal else FontWeight.Medium,
                                color = if (by == 0) palette.muted else palette.amber, align = TextAlign.Center, maxLines = 1,
                            )
                        }
                        StepButton(R.drawable.ic_plus, "${prayer.arabic}: أبعد دقيقة", { move(1) }.takeIf { by < 30 })
                    }
                    if (prayer != Prayer.ISHA) Line()
                }
            }
        }
    }
}

private fun short(n: Int): String = when (n) {
    1 -> "دقيقة"
    2 -> "دقيقتين"
    in 3..10 -> "$n دقائق"
    else -> "$n دقيقة"
}
