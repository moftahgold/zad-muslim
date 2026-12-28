package com.zadalmuslim.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Reminder
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.core.AlertSettings
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Prayer

@Composable
fun AlertsScreen(settings: Settings) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val changeAll = rememberChange()
    fun change(edit: (AlertSettings) -> AlertSettings) = changeAll { it.copy(alerts = edit(it.alerts)) }
    val alerts = settings.alerts
    val now = rememberNow(60_000)
    val zone = settings.home.zone
    val today = CivilDate.at(now, zone)
    val times = remember(settings, today) { settings.planner.times(today) }
    fun clock(at: Long) = Words.clock(at, zone, settings.clock24)

    var chosen by rememberSaveable { mutableStateOf(settings.planner.next(now).first) }
    // Permissions are given in system screens, so they are read again on the way back.
    var visits by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visits++ }
    val canFloat = remember(visits) { Phone.canFloat(context) }
    val canSilence = remember(visits) { Phone.canSilence(context) }

    Page("التنبيهات", nav::back, 392.dp, hero = {
        Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, top = 76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Switcher(Prayer.prayers.map { it.arabic }, Prayer.prayers.indexOf(chosen), { chosen = Prayer.prayers[it] })
            val lead = alerts.leads[chosen.ordinal]
            val bell = alerts.bells[chosen.ordinal]
            fun move(by: Int) = change { a ->
                a.copy(leads = a.leads.mapIndexed { i, old -> if (i == chosen.ordinal) (old + by).coerceIn(AlertSettings.LEAD_RANGE) else old })
            }
            Text("نبّهني قبل أذان ${chosen.arabic} ${clock(times[chosen])}", Modifier.padding(top = 18.dp), 16.sp)
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                val square = RoundedCornerShape(14.dp)
                RoundButton(R.drawable.ic_minus, "أنقص 5 دقائق", { move(-5) }, shape = square, size = 60.dp, enabled = lead > 0, background = palette.ground)
                Row(Modifier.weight(1f), Arrangement.Center, Alignment.Bottom) {
                    if (lead == 0) {
                        Text("بلا تنبيه", Modifier.padding(vertical = 18.dp), 30.sp, FontWeight.Light)
                    } else {
                        Text("$lead", size = 72.sp, weight = FontWeight.Light, lineHeight = 1.1.em, maxLines = 1)
                        Text(if (lead in 3..10) "دقائق" else "دقيقة", Modifier.padding(start = 8.dp, bottom = 14.dp), 17.sp)
                    }
                }
                RoundButton(R.drawable.ic_plus, "زد 5 دقائق", { move(5) }, shape = square, size = 60.dp, enabled = lead < 60, background = palette.ground)
            }
            Text(
                when {
                    !bell -> "تنبيه ${chosen.arabic} متوقف. شغّله من جرسه في الرئيسية."
                    lead == 0 -> "يصلك الأذان في وقته فقط"
                    else -> "يصلك التنبيه الساعة ${clock(times[chosen] - lead * MINUTE_MS)}"
                },
                Modifier.padding(top = 4.dp), 15.sp, FontWeight.Medium, align = TextAlign.Center,
            )
            Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                for (minutes in listOf(5, 10)) {
                    SoftButton("$minutes دقائق لكل الصلوات", {
                        change { a -> a.copy(leads = Prayer.entries.map { if (it.isPrayer) minutes else a.leads[it.ordinal] }) }
                    }, Modifier.weight(1f), size = 13.5.sp, background = palette.ground)
                }
            }
        }
    }) {
        section("sound") {
            Card {
                SettingRow("صوت الأذان", Sounds.name(settings.sound), onClick = { nav.open(Screen.SOUND) }) { Chevron() }
                VolumeRow(settings, changeAll)
                Line()
                SettingRow("يبدأ خافتًا", "ثم يرتفع إلى المستوى الذي اخترته", last = true) {
                    Switch(settings.fadeIn, "يبدأ خافتًا") { on -> changeAll { it.copy(fadeIn = on) } }
                }
            }
            Gap(10.dp)
        }
        section("bubbles") {
            Card {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Heading("فقاعات الأذكار", Modifier.weight(1f))
                    TextLink("شاهد مثالًا") { Reminder.show(context, Event(EventType.MORNING, now, today, 0)) }
                }
                Line()
                if (!canFloat) {
                    SettingRow("اسمح بالفقاعات", "بغير هذا الإذن تصلك الأذكار إشعارات عادية", R.drawable.ic_beads, amber = true, onClick = { Phone.openFloat(context) }) { Chevron() }
                }
                TimedRow(
                    "أذكار الصباح", clock(times[Prayer.FAJR] + alerts.morningAfterFajr * MINUTE_MS), alerts.morning,
                    alerts.morningAfterFajr, AlertSettings.MORNING_RANGE, 5, { on -> change { it.copy(morning = on) } }, { v -> change { it.copy(morningAfterFajr = v) } },
                )
                TimedRow(
                    "أذكار المساء", clock(times[Prayer.ASR] + alerts.eveningAfterAsr * MINUTE_MS), alerts.evening,
                    alerts.eveningAfterAsr, AlertSettings.EVENING_RANGE, 5, { on -> change { it.copy(evening = on) } }, { v -> change { it.copy(eveningAfterAsr = v) } },
                )
                SettingRow("تسبيح كل ساعة", "يتوقف وقت الصلاة", last = true) {
                    Switch(alerts.hourly, "تسبيح كل ساعة") { on -> change { it.copy(hourly = on) } }
                }
            }
            Gap(10.dp)
        }
        section("friday") {
            Card {
                Heading("تذكير الجمعة", Modifier.padding(vertical = 14.dp))
                Line()
                TimedRow(
                    "سورة الكهف", "الجمعة ${Words.clock(alerts.kahfMinute, settings.clock24)}", alerts.kahf,
                    alerts.kahfMinute, AlertSettings.KAHF_RANGE, 15, { on -> change { it.copy(kahf = on) } }, { v -> change { it.copy(kahfMinute = v) } },
                )
                SettingRow("الصلاة على النبي ﷺ", "من مغرب الخميس إلى مغرب الجمعة", last = true) {
                    Switch(alerts.salawat, "تذكير الصلاة على النبي") { on -> change { it.copy(salawat = on) } }
                }
            }
            Gap(10.dp)
        }
        section("silence") {
            Card {
                SettingRow("كتم الرنين وقت الصلاة", "يصمت الهاتف ثم يعود رنينه وحده", last = !alerts.silence) {
                    Switch(alerts.silence, "كتم الرنين وقت الصلاة") { on ->
                        change { it.copy(silence = on) }
                        if (on && !canSilence) Phone.openSilence(context)
                    }
                }
                AnimatedVisibility(alerts.silence) {
                    Column {
                        if (!canSilence) {
                            SettingRow("اسمح بعدم الإزعاج", "بغير هذا الإذن لا يُكتم الرنين", R.drawable.ic_volume_off, amber = true, onClick = { Phone.openSilence(context) }) { Chevron() }
                        }
                        SettingRow("يبدأ بعد الأذان", if (alerts.silenceAfter == 0) "مع الأذان" else Words.minutes(alerts.silenceAfter)) {
                            Steps(alerts.silenceAfter, AlertSettings.SILENCE_AFTER_RANGE, 5, "بدء الكتم") { v -> change { it.copy(silenceAfter = v) } }
                        }
                        SettingRow("مدة الكتم", "${Words.minutes(alerts.silenceFor)}، وساعة كاملة للجمعة") {
                            Steps(alerts.silenceFor, AlertSettings.SILENCE_FOR_RANGE, 5, "مدة الكتم") { v -> change { it.copy(silenceFor = v) } }
                        }
                        val from = times[Prayer.MAGHRIB] + alerts.silenceAfter * MINUTE_MS
                        Text(
                            "في المغرب اليوم: من ${clock(from)} إلى ${clock(from + alerts.silenceFor * MINUTE_MS)}",
                            Modifier.padding(top = 12.dp), weight = FontWeight.Medium,
                        )
                        Text("المنبّه والأذان لا يتأثران.", Modifier.padding(bottom = 14.dp), 13.sp, color = palette.muted)
                    }
                }
            }
            Gap(10.dp)
        }
        section("phone") {
            Card(color = palette.amberCard) {
                SettingRow("لا يصلك الأذان في وقته؟", icon = R.drawable.ic_phone, amber = true, last = true, onClick = { nav.open(Screen.PHONE) }) { Chevron(palette.amber) }
            }
        }
    }
}

@Composable
fun VolumeRow(settings: Settings, change: ((Settings) -> Settings) -> Unit) {
    // Follows the finger here, and is stored once the finger is lifted.
    var volume by remember(settings.volume) { mutableIntStateOf(settings.volume) }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.widthIn(min = 48.dp), contentAlignment = Alignment.Center) { Icon(R.drawable.ic_volume, 22.dp, palette.accent) }
        VolumeSlider(volume, { volume = it.coerceAtLeast(5) }, Modifier.weight(1f)) { change { it.copy(volume = volume) } }
        Text("$volume%", Modifier.widthIn(min = 46.dp), 15.sp, FontWeight.SemiBold, align = TextAlign.Center, direction = androidx.compose.ui.text.style.TextDirection.Ltr)
    }
}

@Composable
private fun TimedRow(
    title: String, about: String, on: Boolean, value: Int, range: IntRange, step: Int, onSwitch: (Boolean) -> Unit, onMove: (Int) -> Unit,
) = SettingRow(title, about) {
    if (on) Steps(value, range, step, title, onMove)
    Switch(on, title, onSwitch)
}

@Composable
private fun Steps(value: Int, range: IntRange, step: Int, name: String, onMove: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    StepButton(R.drawable.ic_minus, "$name: أبكر أو أقل", { onMove((value - step).coerceIn(range)) }.takeIf { value > range.first })
    StepButton(R.drawable.ic_plus, "$name: أبعد أو أكثر", { onMove((value + step).coerceIn(range)) }.takeIf { value < range.last })
}
