package com.zadalmuslim.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Mushaf
import com.zadalmuslim.app.data.MushafLook
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.Shelf
import com.zadalmuslim.app.data.Surahs
import com.zadalmuslim.app.data.Trouble
import com.zadalmuslim.app.data.Words
import kotlinx.coroutines.delay
import java.util.Locale

/** A size as people know it from their phone: whole megabytes, and a digit more below ten. */
internal fun megabytes(bytes: Long): String {
    val size = bytes / 1e6
    return (if (size < 9.95) String.format(Locale.ROOT, "%.1f", size) else "${Math.round(size)}") + " ميغابايت"
}

/** What stands in the place of a page until it is there. The page can still be turned beside it. */
@Composable
internal fun PageOnItsWay(state: MushafState, pages: MushafPages, look: MushafLook, modifier: Modifier = Modifier) {
    if (state.isShown) return
    // Most pages are there in a moment, and a word about each would only flicker.
    var isSlow by remember(state.page) { mutableStateOf(false) }
    LaunchedEffect(state.page) {
        delay(350)
        isSlow = true
    }
    val trouble = state.trouble
    // A page that is on the phone is only being drawn.
    if (trouble == null && (!isSlow || pages.shelf.value.has(state.page))) return
    val ink = Color(if (look.isDark) 0xFFECF3EE else 0xFF17231E)
    val soft = Color(if (look.isDark) 0xFFB6C4BC else 0xFF4F5B55)
    Column(
        modifier.widthIn(max = 340.dp).padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite }
            // With very large letters on a low screen. Otherwise the page is still turned from here too.
            .then(if (isTight()) Modifier.verticalScroll(rememberScrollState()) else Modifier),
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Icon(if (trouble == null) R.drawable.ic_cloud_down else R.drawable.ic_quran, 34.dp, soft)
        val (title, about) = when (trouble) {
            null -> "جارٍ تنزيل الصفحة ${state.page}" to "تنزل مرة واحدة، ثم تبقى في هاتفك."
            Trouble.OFFLINE -> "تعذّر الاتصال بالإنترنت" to
                "الصفحة ${state.page} من ${nameOf(pages.isQalun)} لم تنزل بعد. ستظهر وحدها حين يعود الاتصال، ثم تبقى في هاتفك."
            Trouble.FULL -> "ذاكرة الهاتف ممتلئة" to "أفرغ مساحة صغيرة في هاتفك، ثم حاول مرة أخرى."
            else -> "تعذّر تنزيل الصفحة ${state.page}" to "الخادم لا يستجيب الآن، وسيحاول التطبيق مرة أخرى بعد قليل."
        }
        Text(title, size = 17.sp, weight = FontWeight.SemiBold, color = ink, align = TextAlign.Center)
        Text(about, size = 14.sp, color = soft, align = TextAlign.Center)
        if (trouble != null) SoftButton("حاول مرة أخرى", state::tryAgain, Modifier.padding(top = 6.dp), background = palette.tint)
    }
}

private enum class Question { NONE, COST, DELETE }

/** One riwayah as a whole: how much of it is on the phone, and the way to get the rest or to give the room back. */
@Composable
internal fun WholeMushaf(pages: MushafPages, modifier: Modifier = Modifier, asksCost: Boolean = false) {
    val context = LocalContext.current
    val shelf by pages.shelf.collectAsState()
    var question by remember(pages) { mutableStateOf(if (asksCost && !pages.isBundled) Question.COST else Question.NONE) }
    val isComing = shelf.wanted.isNotEmpty()
    // A juz that was asked for in the meantime answers it.
    LaunchedEffect(isComing) { if (isComing && question == Question.COST) question = Question.NONE }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.card).padding(14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        val (title, about) = stateOf(pages, shelf)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).background(palette.tint, RoundedCornerShape(14.dp)), Alignment.Center) {
                Icon(if (shelf.isWhole) R.drawable.ic_check else R.drawable.ic_cloud_down, 22.dp, palette.accent)
            }
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 16.sp, FontWeight.SemiBold)
                Text(about, size = 13.sp, color = palette.muted)
            }
        }
        if (isComing) reach(shelf).let { (there, all) -> ProgressLine(there / all.toFloat()) }
        val soft = palette.ground
        when {
            question == Question.COST && !isComing -> {
                Text("أنت على بيانات الهاتف. سيأخذ التنزيل ${megabytes(pages.missing(shelf))} من باقتك.", size = 14.sp)
                Buttons {
                    SoftButton("نزّل الآن", { question = Question.NONE; pages.wantAll(mayCost = true) }, Modifier.weight(1f), background = palette.tint)
                    SoftButton("انتظر واي فاي", { question = Question.NONE; pages.wantAll(mayCost = false) }, Modifier.weight(1f), background = soft)
                }
            }
            question == Question.DELETE -> {
                Text("تُحذف صفحات ${nameOf(pages.isQalun)} من هاتفك، وتبقى علاماتك ووردك. وتحتاج بعدها إلى الإنترنت لتنزل كل صفحة حين تفتحها.", size = 14.sp)
                Buttons {
                    SoftButton("احذفها", { question = Question.NONE; pages.clear() }, Modifier.weight(1f), background = soft)
                    SoftButton("أبقها", { question = Question.NONE }, Modifier.weight(1f), background = soft)
                }
            }
            isComing -> Buttons {
                when (shelf.trouble) {
                    null -> Unit
                    Trouble.COSTLY -> SoftButton("أكمل ببيانات الهاتف", pages::allowCost, Modifier.weight(1.5f), background = palette.tint)
                    else -> SoftButton("أكمل الآن", { pages.goOn() }, Modifier.weight(1f), background = palette.tint)
                }
                SoftButton("أوقف التنزيل", { pages.forget(1..30) }, Modifier.weight(1f), background = soft)
            }
            !shelf.isWhole -> MainButton("نزّل الكل", {
                if (MushafPages.isCostly(context)) question = Question.COST else pages.wantAll(mayCost = false)
            }, Modifier.fillMaxWidth(), 50.dp, 16.sp)
        }
        val taken = pages.taken(shelf)
        if (question == Question.NONE && taken > 0 && (!isComing || shelf.trouble == Trouble.FULL)) {
            SoftButton("احذف ما نزل، ${megabytes(taken)}", { question = Question.DELETE }, Modifier.fillMaxWidth(), background = soft)
        }
    }
}

/** What there is to say about it, as a title and a line below. */
private fun stateOf(pages: MushafPages, shelf: Shelf): Pair<String, String> {
    val name = nameOf(pages.isQalun)
    val left = megabytes(pages.missing(shelf))
    val reached = reach(shelf).let { (there, all) -> 
        if (there == 0) "لم تصل أي صفحة من $all بعد." else "وصلت ${Words.counted(there, "صفحة", "صفحتان", "صفحات", "صفحة")} من $all."
    }
    return when (shelf.trouble) {
        Trouble.FULL -> "ذاكرة الهاتف ممتلئة" to "$reached أفرغ مساحة قدرها $left، ثم أكمل."
        Trouble.UNREACHABLE -> "توقف التنزيل قليلًا" to "$reached الخادم لا يستجيب الآن، وسيكمل التطبيق وحده بعد قليل."
        Trouble.OFFLINE -> "تعذّر الاتصال بالإنترنت" to "$reached وسيكمل التنزيل وحده حين يعود الاتصال."
        Trouble.COSTLY -> "التنزيل ينتظر شبكة واي فاي" to "$reached وبقي $left."
        null -> when {
            shelf.isWhole -> "$name كاملة في هاتفك" to "تعمل بلا إنترنت."
            shelf.wanted.isEmpty() -> "نزّل $name كاملة" to "$left، ثم تعمل كلها بلا إنترنت."
            else -> when {
                shelf.isWholeWanted -> "جارٍ تنزيل $name"
                shelf.wanted.size == 1 -> "جارٍ تنزيل الجزء ${shelf.wanted.first()}"
                else -> "جارٍ تنزيل ${Words.counted(shelf.wanted.size, "جزء", "جزأين", "أجزاء", "جزءًا")}"
            } to "$reached ويمكنك أن تقرأ الآن."
        }
    }
}

/** How many pages are there, and of how many: of all, or of the juz that are wanted. */
private fun reach(shelf: Shelf): Pair<Int, Int> {
    if (shelf.wanted.isEmpty() || shelf.isWholeWanted) return shelf.count to Surahs.PAGES
    val juz = shelf.wanted.map(MushafPages::pagesOf)
    return juz.sumOf(shelf::countOf) to juz.sumOf { it.count() }
}

@Composable
private fun Buttons(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), content = content)

/** At the end of the row of a juz: whether it is on the phone, or the way to get it. */
@Composable
internal fun KeepJuz(pages: MushafPages, shelf: Shelf, juz: Int) {
    val range = MushafPages.pagesOf(juz)
    val there = shelf.countOf(range)
    when {
        there == range.count() -> Box(Modifier.size(48.dp), Alignment.Center) { Icon(R.drawable.ic_check, 20.dp, palette.accent, "الجزء $juz في هاتفك") }
        juz in shelf.wanted -> Box(
            Modifier.size(48.dp).pressable(
                when {
                    shelf.trouble != null -> "توقف تنزيل الجزء $juz، وصلت $there من ${range.count()} صفحة"
                    juz == shelf.wanted.min() -> "جارٍ تنزيل الجزء $juz، وصلت $there من ${range.count()} صفحة"
                    else -> "الجزء $juz ينتظر دوره"
                } + ". اضغط لإلغائه",
            ) { pages.forget(listOf(juz)) },
            Alignment.Center,
        ) {
            // Those whose turn has not come yet only show that they wait.
            if (there == 0) Icon(R.drawable.ic_clock, 20.dp, palette.muted)
            else Text("${there * 100 / range.count()}%", size = 13.sp.upTo(1.4f), weight = FontWeight.SemiBold, color = palette.accent, maxLines = 1)
        }
        else -> RoundButton(
            R.drawable.ic_cloud_down, "نزّل الجزء $juz، ${megabytes(pages.size(juz))}", { pages.want(juz) },
            background = Color.Transparent, color = palette.muted,
        )
    }
}

/** Asked once, when the mushaf is opened for the first time: which riwayah, and how it gets to the phone. */
@Composable
internal fun ColumnScope.HowToKeep(mushaf: Mushaf, pages: MushafPages, change: ((Mushaf) -> Mushaf) -> Unit, close: () -> Unit) = Column(
    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(10.dp),
) {
    val context = LocalContext.current
    val shelf by pages.shelf.collectAsState()
    var asksCost by remember(pages) { mutableStateOf(false) }
    Text("لا تأتي صفحات المصحف مع التطبيق ليبقى خفيفًا، بل تنزل من الإنترنت. وكل صفحة تنزل تبقى في هاتفك، وتقرؤها بعد ذلك بلا إنترنت.", size = 15.sp, color = palette.muted)
    RiwayahSwitcher(mushaf) {
        // Another choice, and not one more.
        pages.forget(1..30)
        change(it)
    }
    if (asksCost || shelf.isWhole || shelf.wanted.isNotEmpty()) {
        WholeMushaf(pages, asksCost = asksCost)
        MainButton("ابدأ القراءة", close, Modifier.fillMaxWidth())
    } else {
        Choice(R.drawable.ic_cloud_down, "نزّلها كاملة الآن", "${megabytes(pages.missing(shelf))}، ويمكنك أن تقرأ أثناء التنزيل", isMain = true) {
            if (MushafPages.isCostly(context)) asksCost = true else pages.wantAll(mayCost = false)
        }
        Choice(R.drawable.ic_quran, "صفحة صفحة وأنا أقرأ", "تنزل الصفحة حين تفتحها، ${megabytes(pages.size / Surahs.PAGES * 20)} لكل 20 صفحة", isMain = false, close)
    }
    Text("وتجد تنزيل المصحف كاملًا، أو جزء واحد، في الفهرس ثم «الأجزاء».", size = 13.sp, color = palette.muted)
}

@Composable
private fun Choice(icon: Int, title: String, about: String, isMain: Boolean, onChoose: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 72.dp).pressable(onClick = onChoose).clip(RoundedCornerShape(14.dp))
        .background(if (isMain) palette.button else palette.card).padding(horizontal = 16.dp, vertical = 12.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    val ink = if (isMain) palette.onButton else palette.ink
    Icon(icon, 26.dp, ink)
    Column(Modifier.weight(1f)) {
        Text(title, size = 16.sp, weight = FontWeight.SemiBold, color = ink)
        Text(about, size = 13.sp, color = if (isMain) palette.onButton else palette.muted)
    }
    Chevron(ink)
}
