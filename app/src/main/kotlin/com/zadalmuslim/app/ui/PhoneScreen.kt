package com.zadalmuslim.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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

/**
 * Everything on this phone that could hold back an adhan, and a real test.
 * [onDone] is for the end of the first start, where there is nothing to go back to.
 */
@Composable
fun PhoneScreen(onDone: (() -> Unit)? = null) {
    // At the first start there is no way back yet, and nothing that could navigate.
    val back = if (onDone == null) LocalNav.current::back else null
    val context = LocalContext.current
    var visits by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visits++ }
    // The pages of the maker that the user went to. No phone tells what was pressed there.
    var visited by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf("") }
    var testAt by rememberSaveable { mutableLongStateOf(0L) }

    val all = remember { needs(context) }
    val granted = remember(visits) { all.associate { it.key to it.granted(context) } }
    val (extra, vital) = all.partition { it.optional }
    val left = vital.count { granted[it.key] != true && it.key !in visited.split(',') }
    LaunchedEffect(testAt) {
        if (testAt == 0L) return@LaunchedEffect
        delay((testAt - System.currentTimeMillis()).coerceAtLeast(0) + 3000)
        testAt = 0
    }

    fun go(need: Need) {
        if (granted[need.key] == null) visited = "$visited,${need.key}"
        need.open(context)
    }

    Page("ضبط الهاتف", back, 240.dp, actions = { if (onDone == null) NightButton() }, hero = {
        Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 80.dp, bottom = 26.dp)) {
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
                if (left == 0) "جرّب التنبيه مرة والشاشة مغلقة، لتتأكد أن الأذان يصلك."
                else Phone.maker()?.why ?: "بعض الهواتف توقف التطبيقات لتوفير البطارية، فقد يتأخر الأذان.",
                Modifier.padding(top = 4.dp, bottom = 16.dp),
            )
            ProgressLine((vital.size - left) / vital.size.toFloat(), track = palette.ground)
        }
    }, footer = {
        if (testAt > 0) {
            Text(
                "أغلق الشاشة الآن وانتظر.", Modifier.fillMaxWidth().padding(bottom = 10.dp), 14.sp,
                color = palette.muted, align = TextAlign.Center,
            )
        }
        val test = {
            if (testAt == 0L) {
                Alarms.tryOut(context, 10_000)
                testAt = System.currentTimeMillis() + 10_000
            }
        }
        val name = if (testAt > 0) "سيصلك أذان تجريبي بعد 10 ثوانٍ" else "جرّب التنبيه الآن"
        if (onDone == null) {
            MainButton(name, test, Modifier.fillMaxWidth())
        } else {
            SoftButton(name, test, Modifier.fillMaxWidth(), 52.dp, 16.sp)
            Gap(8.dp)
            MainButton("ابدأ استعمال التطبيق", onDone, Modifier.fillMaxWidth())
        }
    }) {
        section("vital") { NeedList(vital, granted, visited.split(','), open, { open = it }, ::go) }
        section("extra") {
            Heading("اختيارية", Modifier.padding(start = 6.dp, top = 22.dp, bottom = 2.dp))
            NeedList(extra, granted, emptyList(), open, { open = it }, ::go)
        }
    }
}

/** One row for each, which opens to show what to press before the page of the phone comes up. */
@Composable
private fun NeedList(needs: List<Need>, granted: Map<String, Boolean?>, visited: List<String>, open: String, onOpen: (String) -> Unit, go: (Need) -> Unit) {
    needs.forEachIndexed { i, need ->
        val done = granted[need.key] == true
        val seen = need.key in visited
        // With one thing to press there is nothing to explain first.
        val explains = need.how.size > 1
        val shown = open == need.key && !done
        Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 80.dp).padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(need.name, size = 17.sp, weight = FontWeight.Medium)
                    Text(need.short, size = 14.sp, color = palette.muted)
                }
                when {
                    done -> Box(
                        Modifier.widthIn(min = 80.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).background(palette.tint).padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("تم ✓", weight = FontWeight.SemiBold, color = palette.accent) }

                    shown -> SoftButton("أخفِ", { onOpen("") }, Modifier.widthIn(min = 80.dp))
                    seen || need.optional -> SoftButton(if (seen) "راجعه" else "اسمح", { if (explains) onOpen(need.key) else go(need) }, Modifier.widthIn(min = 80.dp))
                    else -> MainButton("اسمح", { if (explains) onOpen(need.key) else go(need) }, Modifier.widthIn(min = 80.dp), 48.dp, 15.sp)
                }
            }
            if (shown) {
                HowTo(need, returned = true, failed = false)
                MainButton("افتح الصفحة", { go(need) }, Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp), 52.dp, 16.sp)
            }
        }
        if (i < needs.lastIndex) Line()
    }
}
