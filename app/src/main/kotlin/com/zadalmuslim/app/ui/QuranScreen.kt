package com.zadalmuslim.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.data.FoundVerse
import com.zadalmuslim.app.data.Mushaf
import com.zadalmuslim.app.data.MushafLook
import com.zadalmuslim.app.data.MushafPage
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.MushafPainter
import com.zadalmuslim.app.data.ProgressState
import com.zadalmuslim.app.data.QuranText
import com.zadalmuslim.app.data.Surahs
import com.zadalmuslim.app.data.Tajweed
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.zad
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** A page that stays open this long counts as read. */
private const val READ_AFTER = 20_000L

private fun surahOf(page: Int) = "سورة ${Surahs.names[Surahs.onPage(page) - 1]}"

internal fun nameOf(qalun: Boolean) = if (qalun) "رواية قالون" else "رواية حفص"

/** [open] is a page to start at, or zero for the page read last. */
@Composable
fun QuranScreen(progress: ProgressState, open: Int) {
    val nav = LocalNav.current
    val context = LocalContext.current
    val store = context.zad.progress
    val view = LocalView.current
    val mushaf = progress.mushaf
    val state = rememberMushafState(if (open > 0) open else mushaf.page)
    val look = mushaf.look
    val pages = remember(mushaf.qalun) { MushafPages.get(context, mushaf.qalun) }
    var bars by rememberSaveable { mutableStateOf(true) }
    var sheet by rememberSaveable { mutableStateOf(if (MushafPages.wasAsked(context) || pages.shelf.value.isWhole) "" else "keep") }
    fun change(edit: (Mushaf) -> Mushaf) = store.update { it.copy(mushaf = edit(it.mushaf)) }

    LaunchedEffect(state.page) {
        change { it.copy(page = state.page) }
    }
    LaunchedEffect(state.page, state.isShown) {
        if (!state.isShown) return@LaunchedEffect
        delay(READ_AFTER)
        store.readPage(state.page)
    }
    // What was to be fetched ahead goes on whenever there is a connection.
    LaunchedEffect(pages) {
        pages.goOn()
        MushafPages.connections(context).collect { pages.goOn() }
    }
    // The screen stays on while the mushaf is open.
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    Box(Modifier.fillMaxSize().background(palette.ground).background(palette.card)) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // On a low screen the buttons fit in one row, and the page gets the room.
            val low = maxHeight < 700.dp
            Column(Modifier.fillMaxSize()) {
                if (bars) {
                    Row(
                        Modifier.fillMaxWidth().statusBarsPadding().heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RoundButton(R.drawable.ic_chevron_right, "رجوع", nav::back, background = palette.ground)
                        Column(Modifier.weight(1f).pressable("${surahOf(state.page)}، افتح الفهرس") { sheet = "index" }) {
                            Text(surahOf(state.page), size = 18.sp, weight = FontWeight.SemiBold, lineHeight = 1.3.em, maxLines = 1)
                            Text("الجزء ${Surahs.juz(state.page)}، ${nameOf(mushaf.qalun)}", size = 13.sp, color = palette.muted, maxLines = 1)
                        }
                        RoundButton(R.drawable.ic_palette, "نسخة المصحف وألوانه", { sheet = "look" }, background = palette.ground)
                        RoundButton(R.drawable.ic_menu, "الفهرس والعلامات", { sheet = "index" }, background = palette.ground)
                        SettingsButton(background = palette.ground)
                    }
                    Line()
                }
                Box(
                    Modifier.weight(1f).fillMaxWidth().background(Color(look.ground))
                        .then(if (bars) Modifier else Modifier.statusBarsPadding()),
                ) {
                    MushafView(state, pages, look, { if (state.lit != null) state.lit = null else bars = !bars }, Modifier.fillMaxSize())
                    PageOnItsWay(state, pages, look, Modifier.align(Alignment.Center))
                    if (state.page in mushaf.marks) {
                        Icon(
                            R.drawable.ic_bookmark_full, 30.dp, if (look.isDark) Color(0xFFE3C383) else Color(0xFF785A19), "صفحة عليها علامة",
                            Modifier.align(Alignment.TopEnd).padding(end = 4.dp),
                        )
                    }
                }
                if (bars) {
                    Line()
                    // The bar of the app lies under it, with the room of the system buttons.
                    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!low) Marks(mushaf, state, ::change)
                        Controls(mushaf, state, low, ::change)
                    }
                }
            }
        }
        when (sheet) {
            "index" -> Sheet("الفهرس", { sheet = "" }) { close -> MushafIndex(mushaf, state, ::change, close = close) }
            "look" -> Sheet("نسخة المصحف", { sheet = "" }) { MushafLooks(mushaf, ::change) }
            "keep" -> Sheet("كيف تريد المصحف؟", { sheet = ""; MushafPages.setAsked(context) }, tall = false) { close -> HowToKeep(mushaf, pages, ::change, close) }
        }
    }
}

private fun Mushaf.toggle(page: Int) = copy(marks = if (page in marks) marks - page else marks + page)

@Composable
private fun Marks(mushaf: Mushaf, state: MushafState, change: ((Mushaf) -> Mushaf) -> Unit) {
    val last = mushaf.marks.lastOrNull()?.takeIf { it != state.page }
    val on = state.page in mushaf.marks
    val name = if (on) "أزل العلامة" else "علّم الصفحة"
    // The way back to the marked page needs the room more.
    val short = last != null && isTight()
    Row(Modifier.fillMaxWidth().widthIn(max = CONTENT_WIDTH), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (last != null) {
            Row(
                Modifier.weight(1f).heightIn(min = 54.dp).pressable("عُد إلى علامتك، ${surahOf(last)}، صفحة $last") { state.goTo(last) }
                    .clip(RoundedCornerShape(12.dp)).background(Color(0xFF113D3E)).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(R.drawable.ic_bookmark_full, 22.dp, Color.White)
                Column(Modifier.weight(1f)) {
                    Text("عُد إلى علامتك", weight = FontWeight.SemiBold, color = Color.White, lineHeight = 1.35.em, maxLines = 1)
                    Text("${surahOf(last)}، صفحة $last", size = 13.sp, color = Color.White, lineHeight = 1.35.em, maxLines = 1)
                }
                Icon(R.drawable.ic_undo, 20.dp, Color.White)
            }
        }
        Row(
            (if (last == null) Modifier.weight(1f) else Modifier).heightIn(min = 54.dp).pressable(name) { change { it.toggle(state.page) } }
                .clip(RoundedCornerShape(12.dp)).background(palette.tint).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        ) {
            Icon(if (on) R.drawable.ic_bookmark_full else R.drawable.ic_bookmark, 22.dp, palette.accent)
            if (!short) Text(name, weight = FontWeight.SemiBold, color = palette.accent, maxLines = 1)
        }
    }
}

@Composable
private fun Controls(mushaf: Mushaf, state: MushafState, low: Boolean, change: ((Mushaf) -> Mushaf) -> Unit) = Row(
    Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    val square = RoundedCornerShape(12.dp)
    val zoomed = state.zoom > 1.01f
    // On a narrow phone one place holds two buttons: the mark, or the way out while the page is zoomed.
    val narrow = low && isTight()
    RoundButton(R.drawable.ic_chevron_right, "الصفحة السابقة", { state.turnBy(-1) }, background = palette.ground, shape = square, enabled = state.page > 1)
    if (!narrow || zoomed) {
        RoundButton(R.drawable.ic_zoom_out, "صغّر الصفحة", { state.zoomTo(state.zoom / 1.35f) }, background = palette.ground, shape = square, enabled = zoomed)
    }
    Column(Modifier.widthIn(min = 84.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("صفحة ${state.page}", size = 16.sp, weight = FontWeight.SemiBold, lineHeight = 1.35.em, maxLines = 1)
        Text("${(state.zoom * 100).roundToInt()}%", size = 13.sp, color = palette.muted, lineHeight = 1.35.em)
    }
    if (low && !(narrow && zoomed)) {
        val on = state.page in mushaf.marks
        RoundButton(
            R.drawable.ic_bookmark, if (on) "أزل العلامة" else "علّم الصفحة", { change { it.toggle(state.page) } },
            background = if (on) palette.button else palette.tint, color = if (on) palette.onButton else palette.accent, shape = square,
        )
    }
    RoundButton(R.drawable.ic_zoom_in, "كبّر الصفحة", { state.zoomTo(state.zoom * 1.35f) }, background = palette.ground, shape = square, enabled = state.zoom < MushafState.MOST)
    RoundButton(R.drawable.ic_chevron_left, "الصفحة التالية", { state.turnBy(1) }, background = palette.ground, shape = square, enabled = state.page < Surahs.PAGES)
}

@Composable
internal fun ColumnScope.MushafIndex(
    mushaf: Mushaf, state: MushafState, change: ((Mushaf) -> Mushaf) -> Unit, start: String = "", close: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var term by rememberSaveable { mutableStateOf(start) }
    val context = LocalContext.current
    fun go(page: Int, verse: Pair<Int, Int>? = null) {
        state.goTo(page, verse)
        close()
    }
    if (!isCramped()) Switcher(listOf("السور", "الأجزاء", "علاماتي"), tab, { tab = it }, background = palette.card, thumb = palette.thumb, onThumb = palette.accent)
    when (tab) {
        0 -> {
            SearchField(term, { term = it }, "سورة أو آية أو رقم صفحة", Modifier.padding(top = 12.dp))
            val wanted = Cities.plain(term).map { it.digitToIntOrNull()?.digitToChar() ?: it }.joinToString("").removePrefix("سوره ").trim()
            val number = wanted.toIntOrNull()
            // Null while the search is still going on.
            val verses by produceState<List<FoundVerse>?>(null, term, mushaf.qalun) {
                value = null
                delay(120)
                value = withContext(Dispatchers.Default) { versesFor(term, wanted, QuranText.open(context, mushaf.qalun)) }
            }
            val shown = remember(wanted) {
                (1..114).filter { wanted.isEmpty() || Cities.plain(Surahs.names[it - 1]).contains(wanted) }
            }
            val list = rememberLazyListState(if (term.isEmpty()) (Surahs.onPage(state.page) - 3).coerceAtLeast(0) else 0)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp), list) {
                if (number != null && number in 1..Surahs.PAGES) {
                    item { IndexRow("$number", "صفحة $number", surahOf(number), "", { go(number) }) }
                }
                items(if (number != null) 0 else shown.size) { i ->
                    val surah = shown[i]
                    val page = Surahs.firstPage[surah - 1]
                    IndexRow(
                        "$surah", Surahs.names[surah - 1],
                        (if (Surahs.isMadinan(surah)) "مدنية" else "مكية") + "، " + Words.counted(Surahs.verses(surah, mushaf.qalun), "آية", "آيتان", "آيات", "آية"),
                        "$page", { go(page) },
                    )
                }
                val found = if (wanted.isEmpty() || number != null) emptyList() else verses.orEmpty()
                if (found.isNotEmpty()) {
                    item { Heading(if (found.size == 1) "آية واحدة" else "في ${Words.counted(found.size, "آية", "آيتين", "آيات", "آية")}", Modifier.padding(top = 18.dp, bottom = 4.dp), size = 15.sp) }
                    items(found.size) { i -> found[i].let { VerseRow(it, mushaf.qalun) { go(it.verse.page, it.verse.surah to it.verse.ayah) } } }
                }
                if (number == null && shown.isEmpty() && verses?.isEmpty() == true) {
                    item { Nothing(if (QuranText.plainOf(term).length < QuranText.SHORTEST) "اكتب ثلاثة أحرف على الأقل." else "لا توجد سورة ولا آية فيها «${term.trim()}».") }
                }
            }
        }
        1 -> {
            val pages = remember(mushaf.qalun) { MushafPages.get(context, mushaf.qalun) }
            val shelf by pages.shelf.collectAsState()
            LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp)) {
                item { WholeMushaf(pages, Modifier.padding(bottom = 6.dp)) }
                items(30) { i ->
                    val page = Surahs.juzPage[i]
                    IndexRow("${i + 1}", "الجزء ${i + 1}", "يبدأ في ${surahOf(page)}", "$page", { go(page) }) { KeepJuz(pages, shelf, i + 1) }
                }
            }
        }
        else -> LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)) {
            val marks = mushaf.marks.asReversed()
            items(marks.size, key = { marks[it] }) { i ->
                IndexRow(null, surahOf(marks[i]), if (i == 0) "آخر علامة وضعتها" else "علامة محفوظة", "${marks[i]}", { go(marks[i]) }) {
                    val remove = { change { it.copy(marks = it.marks - marks[i]) } }
                    RoundButton(R.drawable.ic_trash, "احذف علامة صفحة ${marks[i]}", remove, background = Color.Transparent, color = palette.muted, iconSize = 20.dp)
                }
            }
            if (marks.isEmpty()) item { Nothing("لا علامات بعد. افتح أي صفحة واضغط «علّم الصفحة».") }
        }
    }
}

/** The verses that hold the words, or the one that is asked for by its surah and number. */
private fun versesFor(term: String, wanted: String, text: QuranText): List<FoundVerse> {
    REFERENCE.matchEntire(wanted)?.let { match ->
        val (name, ayah) = match.destructured
        val surah = name.toIntOrNull() ?: (Surahs.names.indexOfFirst { Cities.plain(it) == name.trim() } + 1)
        text.verse(surah, ayah.toInt())?.let { return listOf(FoundVerse(it, IntRange.EMPTY)) }
    }
    return text.find(term)
}

private val REFERENCE = Regex("""(\d{1,3}|\D+?)[\s:،]+(?:الايه\s+)?(\d{1,3})""")

@Composable
private fun VerseRow(found: FoundVerse, qalun: Boolean, onOpen: () -> Unit) = Column {
    val verse = found.verse
    val (text, lit) = remember(found) { found.excerpt() }
    val accent = palette.accent
    val tint = palette.tint
    Column(Modifier.fillMaxWidth().pressable(onClick = onOpen).padding(horizontal = 4.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        BasicText(
            buildAnnotatedString {
                append(text)
                if (!lit.isEmpty()) addStyle(SpanStyle(color = accent, background = tint), lit.first, lit.last)
            },
            style = TextStyle(
                color = palette.ink, fontSize = 20.sp, lineHeight = 1.8.em, textDirection = TextDirection.Rtl,
                fontFamily = if (qalun) UthmanicQalun else UthmanicHafs,
            ),
        )
        Row(Modifier.fillMaxWidth()) {
            Text("سورة ${Surahs.names[verse.surah - 1]}، الآية ${verse.ayah}", Modifier.weight(1f), size = 13.sp, color = palette.muted)
            Text("صفحة ${verse.page}", size = 13.sp, color = palette.muted)
        }
    }
    Line()
}

@Composable
private fun Nothing(text: String) = Text(text, Modifier.fillMaxWidth().padding(top = 24.dp), color = palette.muted, align = TextAlign.Center)

@Composable
private fun IndexRow(number: String?, name: String, about: String, page: String, onOpen: () -> Unit, end: @Composable () -> Unit = {}) = Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).heightIn(min = 66.dp).pressable(onClick = onOpen).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(42.dp).background(if (number == null) Color(0xFF113D3E) else palette.tint, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                if (number == null) Icon(R.drawable.ic_bookmark_full, 20.dp, Color.White) else Text(number, weight = FontWeight.SemiBold, color = palette.accent, maxLines = 1)
            }
            Column(Modifier.weight(1f)) {
                Text(name, size = 17.sp, weight = FontWeight.SemiBold, lineHeight = 1.4.em)
                Text(about, size = 13.sp, color = palette.muted)
            }
            Text(page, color = palette.muted)
        }
        end()
    }
    Line()
}

@Composable
internal fun RiwayahSwitcher(mushaf: Mushaf, change: ((Mushaf) -> Mushaf) -> Unit) = Switcher(
    listOf("حفص عن عاصم", "قالون عن نافع"), if (mushaf.qalun) 1 else 0, { i -> change { it.copy(qalun = i == 1) } },
    background = palette.card, thumb = palette.thumb, onThumb = palette.accent,
)

@Composable
internal fun ColumnScope.MushafLooks(mushaf: Mushaf, change: ((Mushaf) -> Mushaf) -> Unit) = Column(
    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    RiwayahSwitcher(mushaf, change)
    val context = LocalContext.current
    WholeMushaf(remember(mushaf.qalun) { MushafPages.get(context, mushaf.qalun) })
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for ((style, name, about) in listOfNotNull(
            Triple(MushafLook.PLAIN, "مصحف المدينة", "حبر واضح بلا ألوان"),
            Triple(MushafLook.TAJWEED, "أحكام التجويد", "كل حكم بلونه، حرفًا حرفًا").takeUnless { mushaf.qalun },
            Triple(MushafLook.AYAHS, "ألوان الآيات", "لكل آية لون، ويعين على الحفظ"),
            Triple(MushafLook.LINES, "ألوان السطور", "سطر ملوّن وسطر بلا لون، فلا تضيع عينك"),
        )) {
            val on = mushaf.look.style == style
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.card)
                    .border(if (on) 2.5.dp else 1.dp, if (on) palette.button else palette.line, RoundedCornerShape(14.dp))
                    .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { change { it.copy(style = style) } }.padding(8.dp),
            ) {
                Sample(mushaf.qalun, MushafLook(style, mushaf.paper))
                Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, weight = FontWeight.SemiBold)
                        Text(about, size = 13.sp, color = palette.muted)
                    }
                    if (on) Icon(R.drawable.ic_check, 22.dp, palette.accent)
                }
                if (on && style == MushafLook.TAJWEED) Legend(mushaf.paper)
            }
        }
    }
    Heading("لون الصفحة", size = 15.sp)
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MushafLook.paperNames.forEachIndexed { i, name ->
            val on = mushaf.paper == i
            Box(
                Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(Color(MushafLook.GROUND[i]))
                    .border(if (on) 2.5.dp else 1.dp, if (on) palette.switchOn else palette.line, RoundedCornerShape(16.dp))
                    .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { change { it.copy(paper = i) } },
                contentAlignment = Alignment.Center,
            ) { Text(name, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (i == 3) Color(0xFFECF3EE) else Color(0xFF17231E)) }
        }
    }
    if (mushaf.qalun) Text("أرقام الآيات هنا على عدّ مصحف قالون، وتختلف قليلًا عن حفص. وألوان التجويد في رواية حفص وحدها.", size = 14.sp, color = palette.muted)
    Text(
        "الصفحات برسم مجمع الملك فهد لطباعة المصحف الشريف.",
        size = 13.sp, color = palette.muted,
    )
}

/** What each colour of the tajweed pages means, on the paper that the pages have. */
@Composable
private fun Legend(paper: Int) = Column(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(MushafLook.GROUND[paper])).padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val dark = paper == 3
    for (rule in Tajweed.rules) Row(Modifier.semantics(true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.size(18.dp).background(Color(if (dark) rule.night else rule.ink), RoundedCornerShape(6.dp)))
        Text(rule.name, size = 14.sp, weight = FontWeight.SemiBold, color = Color(if (dark) 0xFFECF3EE else 0xFF17231E))
        Text(rule.about, Modifier.weight(1f), size = 13.sp, color = Color(if (dark) 0xFFB6C4BC else 0xFF4F5B55))
    }
}

/** Three lines of a real page in the chosen look. */
@Composable
private fun Sample(qalun: Boolean, look: MushafLook) {
    val context = LocalContext.current
    val picture by produceState<ImageBitmap?>(null, qalun, look) {
        value = withContext(Dispatchers.Default) {
            val scale = 1000 / MushafPage.WIDTH
            // The third page is one of those that come with the app.
            MushafPages.get(context, qalun).page(3, look.style == MushafLook.TAJWEED)
                ?.let { MushafPainter.draw(it, look, 1000, (76 * scale).roundToInt(), scale, 0f, 36f).asImageBitmap() }
        }
    }
    Box(Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(10.dp)).background(Color(look.ground))) {
        picture?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
