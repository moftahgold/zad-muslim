package com.zadalmuslim.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.data.City
import com.zadalmuslim.app.data.Locator
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Method
import com.zadalmuslim.core.Prayer
import com.zadalmuslim.core.minuteOfDay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** [onDone] tells whether a city was chosen. */
@Composable
fun CityScreen(settings: Settings, onDone: (Boolean) -> Unit) {
    val context = LocalContext.current
    val change = rememberChange()
    val location = rememberLocation()
    var term by rememberSaveable { mutableStateOf("") }
    var draft by remember(settings.home) { mutableStateOf(settings.home) }
    val cities by produceState<Cities?>(null) { value = withContext(Dispatchers.IO) { Cities.load(context) } }
    var found by remember { mutableStateOf(emptyList<City>()) }
    LaunchedEffect(cities, term, settings.home.country) {
        val all = cities ?: return@LaunchedEffect
        found = withContext(Dispatchers.Default) { if (term.isBlank()) all.inCountry(settings.home.country) else all.search(term) }
    }

    val stopTyping = rememberStopTyping()
    val typing = isTyping()
    Page(
        "اختر مدينتك", { onDone(false) }, 176.dp,
        hero = { SearchField(term, { term = it }, "ابحث عن مدينة", Modifier.padding(start = 18.dp, end = 18.dp, top = 78.dp, bottom = 18.dp), palette.ground) },
        footer = {
            MainButton("اعتمد ${draft.city}", {
                // The chosen city stays, unless it is the one the phone found by itself.
                change { it.copy(home = draft, followLocation = it.followLocation && draft == it.home) }
                onDone(true)
            }, Modifier.fillMaxWidth())
        },
    ) {
        if (term.isBlank()) {
            section("auto") {
                Card(color = palette.tint) {
                    Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Icon(R.drawable.ic_target, 24.dp, palette.accent)
                        Column(Modifier.weight(1f)) {
                            Text("حسب موقعي تلقائيًا", size = 16.sp, weight = FontWeight.Medium, color = palette.accent)
                            Text(
                                when (location.finding) {
                                    Finding.SEARCHING -> "نبحث عن مدينتك"
                                    Finding.REFUSED -> "لم يُسمح بالموقع. اسمح به من إعدادات الهاتف، أو اختر مدينتك."
                                    Finding.SWITCHED_OFF -> "الموقع مطفأ في هاتفك، شغّله ثم أعد المحاولة."
                                    Finding.FAILED -> "لم يعرف هاتفك مكانه الآن، اختر مدينتك."
                                    else -> when {
                                        !settings.followLocation -> "المواقيت لمدينة ${settings.home.city}."
                                        Locator.allowed(context) -> "مدينتك الآن ${settings.home.city}، وتتغيّر إذا سافرت."
                                        else -> "قدّرنا مدينتك من توقيت هاتفك. اسمح بالموقع لتتحدّد بدقة."
                                    }
                                },
                                size = 13.sp,
                            )
                        }
                        Switch(settings.followLocation, "حسب موقعي تلقائيًا") { on ->
                            change { it.copy(followLocation = on) }
                            if (on) location.start()
                        }
                    }
                    if (location.finding == Finding.REFUSED) TextLink("افتح إعدادات الهاتف") { Phone.openDetails(context) }
                    if (location.finding == Finding.SWITCHED_OFF) TextLink("شغّل الموقع") { Phone.openLocation(context) }
                }
                Gap(10.dp)
            }
        }
        if (term.isBlank() || !typing) {
            section("today") {
                TodayCard(settings.copy(home = draft))
                Gap(6.dp)
            }
        }
        items(found.size, key = { "${found[it].latin}|${found[it].place}" }) { i ->
            val city = found[i]
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    Choice(city.name, draft.city == city.name && draft.country == city.country, city.countryName, 17.sp) {
                        draft = city.home
                        stopTyping()
                    }
                    Line()
                }
            }
        }
        if (cities != null && found.isEmpty() && term.isNotBlank()) {
            section("none") {
                Text("لا توجد مدينة بهذا الاسم. جرّب اسم أقرب مدينة كبيرة.", Modifier.fillMaxWidth().padding(top = 18.dp), color = palette.muted, align = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun TodayCard(settings: Settings) = Card {
    val zone = settings.home.zone
    val now = rememberNow(60_000)
    val times = remember(settings, now) { settings.planner.times(CivilDate.at(now, zone)) }
    Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Heading("مواقيت اليوم في ${settings.home.city}", size = 15.sp, align = TextAlign.Center)
        // Two rows of three when the text of the phone is large.
        val columns = if (androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f) 3 else 6
        for (row in Prayer.entries.chunked(columns)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                for (prayer in row) {
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(prayer.arabic, size = 13.sp, color = palette.muted, maxLines = 1)
                        Text(Words.bareClock(minuteOfDay(times[prayer], zone), settings.clock24), size = 15.sp, weight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
        val offset = zone.getOffset(now) / 60_000
        val hours = "${if (offset < 0) "-" else "+"}${kotlin.math.abs(offset) / 60}" + if (offset % 60 != 0) ":${kotlin.math.abs(offset) % 60}" else ""
        Text(
            "طريقة الحساب: ${(settings.method ?: Method.forCountry(settings.home.country)).arabic}\nتوقيت المدينة: غرينتش \u2066$hours\u2069",
            Modifier.padding(top = 10.dp), 13.sp, color = palette.muted, align = TextAlign.Center,
        )
    }
}
