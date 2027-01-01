package com.zadalmuslim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Adhkar
import com.zadalmuslim.app.data.Chapter
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.data.ProgressState
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val groupIcons = listOf(
    R.drawable.ic_mosque, R.drawable.ic_night_day, R.drawable.ic_home, R.drawable.ic_heart, R.drawable.ic_food, R.drawable.ic_plane,
    R.drawable.ic_bier, R.drawable.ic_rain, R.drawable.ic_family, R.drawable.ic_kaaba, R.drawable.ic_star,
)

fun ProgressState.done(chapter: Chapter): Int =
    counts[chapter.index]?.let { said -> chapter.items.indices.count { said.getOrElse(it) { 0 } >= chapter.items[it].times } } ?: 0

private fun adhkarCount(n: Int) = Words.counted(n, "ذكر واحد", "ذكران", "أذكار", "ذكرًا")

@Composable
fun rememberAdhkar(): Adhkar? {
    val context = LocalContext.current
    return produceState(Adhkar.ready) { value = withContext(Dispatchers.IO) { Adhkar.load(context) } }.value
}

@Composable
fun AdhkarScreen(settings: Settings, progress: ProgressState) {
    val nav = LocalNav.current
    val adhkar = rememberAdhkar() ?: return
    val now = rememberNow(60_000)
    val next = remember(settings, now) { settings.planner.next(now).first }
    // After Isha come the adhkar of sleep, from Asr those of the evening, and before that those of the morning.
    val due = when (next) {
        Prayer.FAJR -> adhkar.sleep
        Prayer.MAGHRIB, Prayer.ISHA -> adhkar.evening
        else -> adhkar.morning
    }
    var term by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableIntStateOf(0) }
    val index = remember(adhkar) { adhkar.chapters.map { c -> Cities.plain(c.title + " " + c.items.joinToString(" ") { it.text }) } }
    val shown = remember(term, group, adhkar) {
        val wanted = Cities.plain(term)
        adhkar.chapters.filter { if (wanted.isNotEmpty()) wanted in index[it.index] else group == 0 || it.group == group - 1 }
    }
    val done = progress.done(due)

    val list = rememberLazyListState()
    val typing = isTyping()
    val bar = with(LocalDensity.current) { 72.dp.roundToPx() } + WindowInsets.statusBars.getTop(LocalDensity.current)
    // Brings the field to the top, so that what is found shows above the keyboard.
    LaunchedEffect(typing) { if (typing) list.animateScrollToItem(2, -bar) }

    Page(
        "الأذكار", bottomBar = true, heroHeight = 286.dp, state = list,
        actions = {
            RoundButton(R.drawable.ic_beads, "المسبحة", { nav.open(Screen.TASBIH) })
            NightButton()
            SettingsButton()
        },
        hero = {
            SmallArch(R.drawable.ic_mosque)
            Column(Modifier.padding(start = 22.dp, end = 160.dp, top = 74.dp, bottom = 14.dp)) {
                Text(
                    when {
                        due === adhkar.sleep -> "قبل أن تنام"
                        next == Prayer.ASR || next == Prayer.ISHA -> "إن لم تقرأها بعد"
                        else -> "حان وقتها الآن"
                    },
                )
                Heading(due.title, size = 28.sp)
                Text(if (done > 0) "قرأت $done من ${due.items.size}" else adhkarCount(due.items.size))
                MainButton(
                    if (done == due.items.size) "اقرأها ثانية" else if (done > 0) "أكمل القراءة" else "ابدأ القراءة",
                    { nav.open(Screen.READER, due.index) }, Modifier.padding(top = 12.dp), 52.dp, 16.sp,
                )
            }
        },
    ) {
        section("quick") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Quick(R.drawable.ic_sunrise, "الصباح", adhkar.morning, progress, true, Modifier.weight(1f))
                Quick(R.drawable.ic_night_star, "المساء", adhkar.evening, progress, false, Modifier.weight(1f))
                Quick(R.drawable.ic_bed, "النوم", adhkar.sleep, progress, false, Modifier.weight(1f))
                Quick(R.drawable.ic_mosque, "بعد الصلاة", adhkar.afterPrayer, progress, true, Modifier.weight(1f))
            }
        }
        section("search") {
            SearchField(term, { term = it }, "ابحث في ${adhkar.chapters.sumOf { it.items.size }} ذكرًا", Modifier.padding(top = 18.dp, bottom = 12.dp))
        }
        if (term.isBlank()) {
            item(key = "groups") { Chips(listOf("الكل") + adhkar.groups, group, { group = it }, Modifier.padding(bottom = 4.dp)) }
        }
        items(shown.size, key = { shown[it].index }) { i ->
            val chapter = shown[i]
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                Column(Modifier.widthIn(max = CONTENT_WIDTH).padding(horizontal = 16.dp)) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 62.dp).pressable { nav.open(Screen.READER, chapter.index) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Icon(groupIcons[chapter.group], 22.dp, palette.accent)
                        Text(chapter.title, Modifier.weight(1f), 16.sp, lineHeight = 1.45.em)
                        Text("${chapter.items.size}", size = 14.sp, color = palette.muted)
                        Icon(R.drawable.ic_chevron_left, 18.dp, palette.muted)
                    }
                    Line()
                }
            }
        }
        if (shown.isEmpty()) {
            section("none") {
                Text("لا يوجد ذكر بهذا اللفظ. جرّب كلمة أقصر.", Modifier.fillMaxWidth().padding(top = 18.dp), color = palette.muted, align = TextAlign.Center)
            }
        }
    }
}

/** The arch at the far side of the top of a screen, with one icon in it. */
@Composable
fun androidx.compose.foundation.layout.BoxScope.SmallArch(icon: Int) {
    val colors = palette
    Canvas(Modifier.matchParentSize().clearAndSetSemantics {}) {
        val unit = density
        withTransform({ translate(0f, size.height - 236f * unit); scale(unit, unit, Offset.Zero) }) {
            drawArch(colors.withGround(colors.sky), Art.arch(24f, 44f, 128f, 200f), Art.arch(24f, 44f, 128f, 200f, 6f)) {}
        }
    }
    Box(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 56.dp).size(128.dp, 60.dp), contentAlignment = Alignment.Center) {
        Icon(icon, 52.dp, palette.gold)
    }
}

@Composable
private fun Quick(icon: Int, name: String, chapter: Chapter, progress: ProgressState, amber: Boolean, modifier: Modifier) {
    val nav = LocalNav.current
    val done = progress.done(chapter)
    Column(modifier.pressable { nav.open(Screen.READER, chapter.index) }, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            // All four in the colour of the app, as the user asked.
            Modifier.size(64.dp).background(palette.tint, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, 28.dp, palette.accent) }
        Text(name, Modifier.padding(top = 4.dp), 14.sp, FontWeight.SemiBold, align = TextAlign.Center, lineHeight = 1.35.em, maxLines = 2)
        Text(if (done > 0) "$done من ${chapter.items.size}" else adhkarCount(chapter.items.size), size = 13.sp, color = palette.muted, maxLines = 1)
    }
}

private val textSizes = listOf(19, 22, 25, 29, 34)

/** One chapter. Tapping a dhikr, or the button that is always under the thumb, counts it. */
@Composable
fun ReaderScreen(chapterIndex: Int, progress: ProgressState) {
    val nav = LocalNav.current
    val store = LocalContext.current.zad.progress
    val haptic = LocalHapticFeedback.current
    val adhkar = rememberAdhkar() ?: return
    val chapter = adhkar.chapters.getOrNull(chapterIndex) ?: return
    val said = progress.counts[chapterIndex] ?: List(chapter.items.size) { 0 }
    val current = chapter.items.indices.firstOrNull { said[it] < chapter.items[it].times }
    val done = progress.done(chapter)
    var source by remember { mutableStateOf<Int?>(null) }
    // The last counts, so that a tap too many can be taken back.
    var log by remember(chapterIndex) { mutableStateOf(emptyList<Pair<Int, Int>>()) }
    val list = rememberLazyListState()

    LaunchedEffect(current) { if (current != null && list.firstVisibleItemIndex != current) list.animateScrollToItem(current) }

    fun count(item: Int) {
        log = (log + (item to said[item])).takeLast(200)
        store.count(chapter, item, said[item] + 1, adhkar)
        haptic.performHapticFeedback(
            if (said[item] + 1 >= chapter.items[item].times) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
        )
    }

    Column(Modifier.fillMaxSize().background(palette.ground)) {
        Column(Modifier.fillMaxWidth().background(palette.ground).background(palette.card).statusBarsPadding().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RoundButton(R.drawable.ic_chevron_right, "رجوع إلى الأذكار", nav::back, background = palette.ground)
                Heading(chapter.title, Modifier.weight(1f), 18.sp)
                LetterButton("ع−", "صغّر الخط", progress.textSize > 0) { store.update { it.copy(textSize = it.textSize - 1) } }
                LetterButton("ع+", "كبّر الخط", progress.textSize < textSizes.lastIndex) { store.update { it.copy(textSize = it.textSize + 1) } }
                SettingsButton(background = palette.ground)
            }
            Row(Modifier.padding(top = 12.dp, start = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ProgressLine(done / chapter.items.size.toFloat(), Modifier.weight(1f))
                Text("$done من ${chapter.items.size}", Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, color = palette.muted)
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(), list, androidx.compose.foundation.layout.PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            itemsIndexed(chapter.items) { i, dhikr ->
                val n = said[i]
                val finished = n >= dhikr.times
                val shape = RoundedCornerShape(12.dp)
                Column(
                    Modifier.widthIn(max = CONTENT_WIDTH).fillMaxWidth().clip(shape).background(if (finished) palette.ground else palette.card)
                        .border(if (i == current) 2.dp else 1.dp, if (i == current) palette.button else palette.line, shape),
                ) {
                    if (finished) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(R.drawable.ic_check, 20.dp, palette.done)
                            Text(dhikr.text.replace('\n', ' '), Modifier.weight(1f), 15.sp, color = palette.muted, maxLines = 1, family = Naskh)
                            RoundButton(
                                R.drawable.ic_undo, "أعد قراءة الذكر ${i + 1}", { store.count(chapter, i, 0, adhkar) },
                                background = palette.ground, color = palette.muted, iconSize = 18.dp,
                            )
                        }
                    } else {
                        Text(
                            dhikr.text,
                            Modifier.fillMaxWidth().pressable { count(i) }.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 6.dp),
                            textSizes[progress.textSize].sp, lineHeight = 1.95.em, family = Naskh,
                        )
                        if (source == i) {
                            Column(Modifier.padding(horizontal = 18.dp)) {
                                Line()
                                Text(dhikr.source, Modifier.padding(vertical = 8.dp), 14.sp, color = palette.muted, lineHeight = 1.8.em)
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) {
                                if (dhikr.source.isNotEmpty()) {
                                    TextLink(if (source == i) "أخفِ المصدر" else "المصدر") { source = if (source == i) null else i }
                                }
                            }
                            Text(
                                if (dhikr.times == 1) "مرة واحدة" else "$n من ${dhikr.times}",
                                Modifier.clip(RoundedCornerShape(10.dp)).background(if (i == current) palette.tint else palette.ground).padding(horizontal = 14.dp, vertical = 6.dp),
                                weight = FontWeight.Medium, color = if (i == current) palette.accent else palette.ink,
                            )
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().background(palette.ground).background(palette.nav)) {
            Line()
            Row(
                Modifier.fillMaxWidth().padding(WindowInsets.navigationBars.asPaddingValues()).padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                MainButton(
                    when {
                        current == null -> "اقرأها ثانية"
                        chapter.items[current].times == 1 -> "قرأت"
                        else -> "عدّ، ${said[current]} من ${chapter.items[current].times}"
                    },
                    {
                        if (current == null) {
                            store.clear(chapter)
                            log = emptyList()
                        } else {
                            count(current)
                        }
                    },
                    Modifier.weight(1f), 60.dp, 18.sp,
                )
                RoundButton(
                    R.drawable.ic_undo, "تراجع", {
                        val (item, old) = log.last()
                        log = log.dropLast(1)
                        store.count(chapter, item, old, adhkar)
                    }, background = palette.card, color = palette.accent, shape = RoundedCornerShape(14.dp), size = 60.dp, enabled = log.isNotEmpty(),
                )
            }
        }
    }
}

@Composable
private fun LetterButton(text: String, label: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(48.dp).pressable(enabled = enabled, onClick = onClick).clip(CircleShape).background(palette.ground)
        .clearAndSetSemantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) { Text(text, size = 16.sp, weight = FontWeight.Medium, color = palette.accent) }
