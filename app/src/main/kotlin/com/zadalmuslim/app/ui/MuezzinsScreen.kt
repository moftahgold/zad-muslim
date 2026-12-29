package com.zadalmuslim.app.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Muezzin
import com.zadalmuslim.app.data.Muezzins
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Recording
import com.zadalmuslim.app.zad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * The famous muezzins. The app opens the page where the user can get the adhan for their own use, and takes
 * what they get there in under the right name.
 */
@Composable
fun MuezzinsScreen(forFajr: Boolean) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val change = rememberChange()
    val settings by context.zad.settings.flow.collectAsStateWithLifecycle()
    val recordings by context.zad.recordings.flow.collectAsStateWithLifecycle()
    val preview = rememberPreview()
    var list by remember { mutableStateOf(Muezzins.load(context)) }
    var tab by rememberSaveable { mutableIntStateOf(if (forFajr) 1 else 0) }
    var opened by rememberSaveable { mutableStateOf("") }
    // The way through the browser or the files of the phone, for when the page does not work here.
    var other by rememberSaveable { mutableStateOf("") }
    val scroll = rememberLazyListState()
    var message by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { Muezzins.refresh(context)?.let { list = it } }

    fun use(recording: Recording) = change { Sounds.choose(it, AdhanSound(recording.id, recording.name), recording.fajr) }

    val all = list.groups.flatMap { it.muezzins }
    fun added(recording: Recording) {
        use(recording)
        message = "أُضيف أذان ${recording.name}، وسيُسمع عند الأذان"
        opened = ""
    }
    all.find { it.id == opened }?.let { muezzin ->
        MuezzinPage(
            muezzin, onClose = { opened = "" }, onAdded = ::added,
            onOther = {
                other = muezzin.id
                opened = ""
            },
        )
        return
    }
    Page("مشاهير المؤذنين", nav::back, 216.dp, scroll, hero = {
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 76.dp, bottom = 22.dp)) {
            Switcher(listOf("الصلوات", "أذان الفجر"), tab, {
                preview.stop()
                message = ""
                tab = it
            })
            Text(
                message.ifEmpty { "اختر مؤذنًا وأضف أذانه إلى هاتفك، فيعمل بعدها بلا إنترنت." },
                Modifier.padding(top = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }, 15.sp,
                if (message.isEmpty()) FontWeight.Normal else FontWeight.Medium,
            )
        }
    }) {
        for (group in list.groups) {
            val shown = group.muezzins.filter { it.fajr == (tab == 1) }
            if (shown.isEmpty()) continue
            section("$tab ${group.title}") {
                Heading(group.title, Modifier.padding(start = 6.dp, top = 6.dp, bottom = 6.dp))
                Card {
                    shown.forEachIndexed { i, muezzin ->
                        val recording = recordings.find { it.muezzin == muezzin.id }
                        val value = recording?.let { AdhanSound(it.id, it.name) }
                        MuezzinRow(
                            muezzin,
                            about = when {
                                value != null && (value.id == settings.sound.id || value.id == settings.fajrSound?.id) -> "أذانك الآن"
                                value != null -> "على هاتفك، اضغط لتختاره"
                                else -> muezzin.about
                            },
                            last = i == shown.lastIndex,
                            onClick = { if (recording != null) use(recording) else opened = muezzin.id },
                        ) {
                            if (value != null) {
                                val on = preview.playing == value
                                RoundButton(
                                    if (on) R.drawable.ic_pause else R.drawable.ic_play, if (on) "أوقف" else "استمع إلى ${muezzin.name}",
                                    { preview.toggle(value, muezzin.fajr) }, background = palette.ground, color = palette.accent, iconSize = 20.dp,
                                )
                            } else {
                                SoftButton("أضف", { opened = muezzin.id }, background = palette.ground)
                            }
                        }
                    }
                }
                Gap(12.dp)
            }
        }
        section("whose") {
            Text(
                list.note,
                Modifier.padding(horizontal = 6.dp, vertical = 4.dp), 13.sp, color = palette.muted,
            )
        }
    }
    all.find { it.id == other }?.let { muezzin -> GetSheet(muezzin, onClose = { other = "" }, onAdded = ::added) }
}

@Composable
private fun MuezzinRow(muezzin: Muezzin, about: String, last: Boolean, onClick: () -> Unit, end: @Composable () -> Unit) = Column {
    Row(
        Modifier.fillMaxWidth().pressable(onClick = onClick).heightIn(min = 66.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(42.dp).background(palette.ground, CircleShape), contentAlignment = Alignment.Center) {
            Icon(R.drawable.ic_mic, 21.dp, palette.accent)
        }
        Column(Modifier.weight(1f)) {
            Text(muezzin.name, size = 16.sp, weight = FontWeight.Medium)
            Text(about, size = 13.sp, color = palette.muted)
        }
        end()
    }
    if (!last) Line()
}

/** Two steps: the page in the browser, then the file that came down. */
@Composable
private fun GetSheet(muezzin: Muezzin, onClose: () -> Unit, onAdded: (Recording) -> Unit) {
    val context = LocalContext.current
    var visited by rememberSaveable(muezzin.id) { mutableStateOf(false) }
    var problem by remember { mutableStateOf("") }
    var source by remember { mutableStateOf<Uri?>(null) }
    val pick = rememberAudioPicker(onNone = { problem = "لا يوجد في هاتفك تطبيق للملفات" }) {
        problem = ""
        source = it
    }
    Sheet(muezzin.name, onClose, tall = false) { close ->
        LaunchedEffect(source) {
            val uri = source ?: return@LaunchedEffect
            val added = withContext(Dispatchers.IO) {
                try {
                    context.zad.recordings.add(context, uri, muezzin.name, muezzin.fajr, muezzin.id)
                } catch (_: IOException) {
                    null
                }
            }
            source = null
            if (added == null) {
                problem = "تعذّر تشغيل هذا الملف. اختر ملف الأذان الذي نزل من الصفحة."
            } else {
                onAdded(added)
                close()
            }
        }
        Steps(
            listOf(
                "افتح صفحته في ${muezzin.site} من متصفح هاتفك، ثم اضغط «${muezzin.button}».",
                "عد إلى هنا واضغط «اختر الملف»، وستجده في التنزيلات.",
            ),
        )
        if (problem.isNotEmpty()) {
            Text(
                problem, Modifier.padding(horizontal = 6.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                14.sp, FontWeight.Medium, palette.amber,
            )
        }
        val open = {
            visited = true
            Phone.openWeb(context, muezzin.page)
        }
        Gap(14.dp)
        MainButton(if (source != null) "نضيف التسجيل" else if (visited) "اختر الملف" else "افتح صفحته", { if (visited) pick() else open() }, Modifier.fillMaxWidth())
        Gap(8.dp)
        SoftButton(if (visited) "افتح صفحته مرة أخرى" else "الملف عندي، أريد اختياره", { if (visited) open() else pick() }, Modifier.fillMaxWidth(), 52.dp, 16.sp)
        Gap(16.dp)
    }
}
