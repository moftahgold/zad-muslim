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

private fun missing(pages: MushafPages, shelf: Shelf): Long = (1..30).sumOf { juz ->
    val range = MushafPages.pagesOf(juz)
    pages.size(juz) * range.count { !shelf.has(it) } / range.count()
}

/** What stands in the place of a page until it is there. The page can still be turned beside it. */
@Composable
internal fun PageOnItsWay(state: MushafState, look: MushafLook, modifier: Modifier = Modifier) {
    if (state.isShown) return
    // Most pages are there in a moment, and a word about each would only flicker.
    var isSlow by remember(state.page) { mutableStateOf(false) }
    LaunchedEffect(state.page) {
        delay(350)
        isSlow = true
    }
    val trouble = state.trouble
    if (!isSlow && trouble == null) return
    val ink = Color(if (look.isDark) 0xFFECF3EE else 0xFF17231E)
    val soft = Color(if (look.isDark) 0xFFB6C4BC else 0xFF4F5B55)
    Column(
        modifier.widthIn(max = 340.dp).padding(horizontal = 24.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally,
    ) {
        Icon(if (trouble == null) R.drawable.ic_cloud_down else R.drawable.ic_quran, 34.dp, soft)
        val (title, about) = when (trouble) {
            null -> "جارٍ تنزيل الصفحة ${state.page}" to "تنزل مرة واحدة، ثم تبقى في هاتفك."
            Trouble.OFFLINE -> "لا إنترنت الآن" to "الصفحة ${state.page} لم تنزل بعد. ستظهر وحدها حين يعود الاتصال، ثم تبقى في هاتفك."
            Trouble.UNREACHABLE -> "تعذّر تنزيل الصفحة ${state.page}" to "المصدر لا يستجيب الآن. حاول بعد قليل."
            Trouble.FULL -> "ذاكرة الهاتف ممتلئة" to "أفرغ مساحة صغيرة في هاتفك، ثم حاول مرة أخرى."
        }
        Text(title, size = 17.sp, weight = FontWeight.SemiBold, color = ink, align = TextAlign.Center)
        Text(about, size = 14.sp, color = soft, align = TextAlign.Center)
        if (trouble != null) SoftButton("حاول مرة أخرى", state::tryAgain, Modifier.padding(top = 6.dp), background = palette.tint)
    }
}

/** The whole mushaf: how much of it is on the phone, and the way to get the rest or to give the room back. */
@Composable
internal fun WholeMushaf(pages: MushafPages, modifier: Modifier = Modifier) {
    val shelf by pages.shelf.collectAsState()
    var asks by remember(pages) { mutableStateOf(false) }
    val isComing = shelf.wanted.isNotEmpty()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.card).padding(14.dp),
        Arrangement.spacedBy(10.dp),
    ) {
        val (title, about) = when {
            shelf.isWhole -> "المصحف كامل في هاتفك" to "يعمل بلا إنترنت، وحجمه ${megabytes(pages.size)}."
            shelf.trouble != null -> when (shelf.trouble) {
                Trouble.FULL -> "ذاكرة الهاتف ممتلئة" to "بقي ${megabytes(missing(pages, shelf))}. أفرغ مساحة، ثم أكمل."
                Trouble.UNREACHABLE -> "توقف التنزيل قليلًا" to "المصدر لا يستجيب الآن، وسيكمل وحده بعد قليل."
                else -> "توقف التنزيل لغياب الإنترنت" to "سيكمل وحده من حيث توقف حين يعود الاتصال."
            }
            shelf.wanted.size == 1 -> "جارٍ تنزيل الجزء ${shelf.wanted.first()}" to progressOf(shelf)
            isComing -> "جارٍ تنزيل المصحف" to progressOf(shelf)
            else -> "نزّل المصحف كاملًا" to "${megabytes(missing(pages, shelf))}، ثم يعمل كله بلا إنترنت."
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(42.dp).background(palette.tint, RoundedCornerShape(14.dp)), Alignment.Center) {
                Icon(if (shelf.isWhole) R.drawable.ic_check else R.drawable.ic_cloud_down, 22.dp, palette.accent)
            }
            Column(Modifier.weight(1f)) {
                Text(title, size = 16.sp, weight = FontWeight.SemiBold)
                Text(about, size = 13.sp, color = palette.muted)
            }
        }
        if (isComing) ProgressLine(shelf.count / Surahs.PAGES.toFloat())
        val soft = palette.ground
        when {
            asks -> {
                Text("تُحذف صفحات هذه الرواية من هاتفك، وتبقى علاماتك ووردك. وتنزل الصفحة من جديد حين تفتحها.", size = 14.sp)
                Buttons {
                    SoftButton("احذفها", { asks = false; pages.clear() }, Modifier.weight(1f), background = soft)
                    SoftButton("أبقها", { asks = false }, Modifier.weight(1f), background = soft)
                }
            }
            shelf.isWhole -> SoftButton("احذفه من الهاتف", { asks = true }, Modifier.fillMaxWidth(), background = soft)
            isComing -> Buttons {
                if (shelf.trouble != null) SoftButton("أكمل الآن", { pages.goOn() }, Modifier.weight(1f), background = palette.tint)
                SoftButton("أوقف التنزيل", { pages.forget(1..30) }, Modifier.weight(1f), background = soft)
            }
            else -> MainButton("نزّل الكل", { pages.want(1..30) }, Modifier.fillMaxWidth(), 50.dp, 16.sp)
        }
    }
}

private fun progressOf(shelf: Shelf) = "وصلت ${Words.counted(shelf.count, "صفحة", "صفحتان", "صفحات", "صفحة")} من ${Surahs.PAGES}. ويمكنك أن تقرأ الآن."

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
            Modifier.size(48.dp).pressable("جارٍ تنزيل الجزء $juz، وصلت $there من ${range.count()} صفحة. اضغط لإيقافه") { pages.forget(listOf(juz)) },
            Alignment.Center,
        ) {
            // Those whose turn has not come yet only show that they wait.
            if (there == 0) Icon(R.drawable.ic_clock, 20.dp, palette.muted)
            else Text("${there * 100 / range.count()}%", size = 13.sp, weight = FontWeight.SemiBold, color = palette.accent, maxLines = 1)
        }
        else -> RoundButton(
            R.drawable.ic_cloud_down, "نزّل الجزء $juz، ${megabytes(pages.size(juz))}", { pages.want(listOf(juz)) },
            background = Color.Transparent, color = palette.muted,
        )
    }
}

/** Asked once, when the mushaf is opened for the first time. */
@Composable
internal fun ColumnScope.HowToKeep(pages: MushafPages, close: () -> Unit) = Column(
    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(bottom = 16.dp), Arrangement.spacedBy(10.dp),
) {
    Text("ليبقى التطبيق خفيفًا، تُنزَّل صفحات المصحف على حدة. كل صفحة تنزل تبقى في هاتفك، وتقرؤها بعد ذلك بلا إنترنت.", size = 15.sp, color = palette.muted)
    Choice(R.drawable.ic_cloud_down, "نزّله كاملًا الآن", "${megabytes(pages.size)}، ويمكنك أن تقرأ أثناء التنزيل", isMain = true) {
        pages.want(1..30)
        close()
    }
    Choice(R.drawable.ic_quran, "صفحة صفحة وأنا أقرأ", "تنزل الصفحة حين تفتحها، ${megabytes(pages.size / Surahs.PAGES * 20)} لكل 20 صفحة", isMain = false, close)
    Text("ولتنزيل جزء واحد، افتح الفهرس ثم «الأجزاء».", size = 13.sp, color = palette.muted)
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
