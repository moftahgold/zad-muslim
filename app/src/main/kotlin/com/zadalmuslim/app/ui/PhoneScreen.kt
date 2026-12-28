package com.zadalmuslim.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.data.Phone
import kotlinx.coroutines.delay

private class Check(val title: String, val about: String, val done: Boolean, val opened: Boolean = false, val open: () -> Unit)

/** Everything on this phone that could hold back an adhan, and a real test. */
@Composable
fun PhoneScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    var visits by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visits++ }
    var autostart by rememberSaveable { mutableStateOf(false) }
    var testAt by rememberSaveable { mutableLongStateOf(0L) }

    val checks = remember(visits, autostart) {
        buildList {
            add(Check("الإشعارات", "ليظهر الأذان على شاشة القفل", Phone.canNotify(context)) { Phone.openNotifications(context) })
            add(Check("المنبهات الدقيقة", "ليأتي الأذان في دقيقته", Phone.canBeExact(context)) { Phone.openExact(context) })
            add(Check("شاشة الأذان والهاتف مقفل", "لتُفتح وحدها وقت الأذان", Phone.canOpenOverLock(context)) { Phone.openOverLock(context) })
            add(Check("قيود البطارية", "أوقفها لهذا التطبيق", Phone.isFreeOfBatteryLimits(context)) { Phone.openBattery(context) })
            // No phone tells whether this one is on, so it is never shown as done.
            if (Phone.strictMaker != null) {
                add(Check("التشغيل التلقائي", "ليعمل بعد إعادة تشغيل الهاتف", false, autostart) {
                    autostart = true
                    Phone.openAutostart(context)
                })
            }
        }
    }
    val left = checks.count { !it.done && !it.opened }
    LaunchedEffect(testAt) {
        if (testAt == 0L) return@LaunchedEffect
        delay((testAt - System.currentTimeMillis()).coerceAtLeast(0) + 3000)
        testAt = 0
    }

    Page("ضبط الهاتف", nav::back, 290.dp, hero = {
        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 22.dp, top = 80.dp)) {
            Heading(
                when (left) {
                    0 -> "هاتفك جاهز للأذان"
                    1 -> "بقيت خطوة واحدة"
                    2 -> "بقيت خطوتان"
                    else -> "بقيت $left خطوات"
                },
                size = 28.sp,
            )
            Text(
                Phone.strictMaker?.let { "هواتف $it توقف التطبيقات لتوفير البطارية، فقد يتأخر الأذان." }
                    ?: "بعض الهواتف توقف التطبيقات لتوفير البطارية، فقد يتأخر الأذان.",
                Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            ProgressLine((checks.size - left) / checks.size.toFloat(), track = palette.ground)
        }
    }, footer = {
        Text(
            if (testAt > 0) "أغلق الشاشة الآن وانتظر." else "جرّب التنبيه ثم أغلق الشاشة، لتتأكد أن الأذان يصلك.",
            Modifier.fillMaxWidth().padding(bottom = 10.dp), 14.sp, color = palette.muted, align = TextAlign.Center,
        )
        MainButton(if (testAt > 0) "سيصلك أذان تجريبي بعد 10 ثوانٍ" else "جرّب التنبيه الآن", {
            if (testAt == 0L) {
                Alarms.tryOut(context, 10_000)
                testAt = System.currentTimeMillis() + 10_000
            }
        }, Modifier.fillMaxWidth())
    }) {
        section("checks") {
            checks.forEachIndexed { i, check ->
                Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(check.title, size = 17.sp, weight = FontWeight.Medium)
                        Text(check.about, size = 14.sp, color = palette.muted)
                    }
                    if (check.done) {
                        Box(
                            Modifier.widthIn(min = 80.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(palette.tint).padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("تم ✓", weight = FontWeight.SemiBold, color = palette.accent) }
                    } else if (check.opened) {
                        SoftButton("افتحه ثانية", check.open)
                    } else {
                        MainButton("افتح", check.open, Modifier.widthIn(min = 80.dp), 48.dp, 15.sp)
                    }
                }
                if (i < checks.lastIndex) Line()
            }
        }
    }
}
