package com.zadalmuslim.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.data.Locator
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Settings

private const val WELCOME = "welcome"
private const val PLACE = "place"
private const val READY = "ready"

/**
 * The first start: one permission at a time, each with its reason and what to press, and all of them can be passed.
 * [again] is for an app that is already set up on a phone that still holds something back.
 */
@Composable
fun IntroScreen(settings: Settings, again: Boolean = false) {
    val context = LocalContext.current
    val change = rememberChange()
    val all = remember { needs(context) }
    // Fixed at the start, so that the line of steps does not change its length on the way.
    val stages = rememberSaveable {
        ArrayList<String>().apply {
            add(WELCOME)
            if (!again) add(PLACE)
            all.filter { it.key != Need.SILENCE && it.granted(context) != true }.forEach { add(it.key) }
            add(READY)
        }
    }
    var at by rememberSaveable { mutableIntStateOf(0) }
    var choosingCity by rememberSaveable { mutableStateOf(false) }
    var readingPrivacy by rememberSaveable { mutableStateOf(false) }
    // The page of the phone was opened, and then the user came back from it.
    var asked by rememberSaveable { mutableStateOf(false) }
    var returned by rememberSaveable { mutableStateOf(false) }

    val stage = stages[at]
    val need = all.find { it.key == stage }

    fun finish() {
        change { it.copy(introDone = true, askedIn = Phone.installedAt(context)) }
        Alarms.armAll(context)
    }

    fun go(to: Int) {
        asked = false
        returned = false
        at = to.coerceIn(0, stages.lastIndex)
    }

    fun next() {
        var to = at + 1
        // One page of the phone can grant more than one thing.
        while (to < stages.lastIndex && all.find { it.key == stages[to] }?.granted?.invoke(context) == true) to++
        go(to)
    }

    val location = rememberLocation(onFound = ::next)
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) next() else returned = true }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!asked) return@LifecycleEventEffect
        asked = false
        if (need?.granted?.invoke(context) == true) next() else returned = true
    }

    if (choosingCity) {
        BackHandler { choosingCity = false }
        CityScreen(settings) { chosen ->
            choosingCity = false
            if (chosen) next()
        }
        return
    }
    if (readingPrivacy) {
        BackHandler { readingPrivacy = false }
        PrivacyScreen(onBack = { readingPrivacy = false })
        return
    }
    BackHandler(at > 0) { go(at - 1) }
    if (stage == READY) {
        PhoneScreen(onDone = ::finish)
        return
    }

    fun open() {
        // Android asks by itself once or twice. After a refusal only its settings are left.
        if (stage == Need.NOTIFY && !returned && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        asked = true
        need?.open?.invoke(context)
    }

    val icon = need?.icon ?: if (stage == PLACE) R.drawable.ic_pin else R.drawable.ic_mosque
    val title = need?.title ?: when {
        stage == PLACE -> "مواقيت مدينتك"
        again -> "أكمل ضبط هاتفك"
        else -> "أهلًا بك في زاد المسلم"
    }
    val about = need?.about ?: when {
        stage == PLACE -> message(location.finding)
            ?: "نستخدم موقعك التقريبي أثناء فتح التطبيق للمواقيت والقبلة، ويبقى على هاتفك."
        again -> "بقيت أذونات يحتاج إليها الأذان ليصلك في وقته والشاشة مقفلة. نفتح لك كل صفحة ونخبرك بما تضغطه."
        else -> "ليصلك الأذان في وقته والشاشة مقفلة، يحتاج التطبيق إلى أذونات من هاتفك. نشرح كل إذن قبل طلبه، ولك أن تتخطى ما لا تريده."
    }
    // Nobody can tell whether a maker's own switch is on, so the user says it.
    val told = returned && need != null && need.granted(context) == null

    val picture = @Composable { modifier: Modifier ->
        Box(modifier) {
            Box(Modifier.fillMaxSize().girih(fadeDown = false))
            Arch(icon, Modifier.fillMaxSize().statusBarsPadding())
            Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp)) {
                SoftButton("تخطَّ الكل", ::finish, background = palette.ground, size = 14.sp)
            }
        }
    }
    val scroll = rememberScrollState()
    // What went wrong stands under the steps, so it is brought into sight. A new step begins at its top.
    LaunchedEffect(at, returned) {
        if (returned) {
            withFrameNanos {}
            scroll.animateScrollTo(scroll.maxValue)
        } else {
            scroll.scrollTo(0)
        }
    }
    val words = @Composable { modifier: Modifier ->
        Column(modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(scroll).widthIn(max = 440.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(
                    Modifier.fillMaxWidth(0.72f).semantics { contentDescription = "الخطوة ${at + 1} من ${stages.size}" },
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    repeat(stages.size) { i -> Box(Modifier.weight(1f).height(5.dp).background(if (i <= at) palette.button else palette.line, CircleShape)) }
                }
                Heading(title, Modifier.padding(top = 18.dp), 26.sp, TextAlign.Center)
                Text(about, Modifier.padding(top = 4.dp), 16.sp, color = palette.muted, align = TextAlign.Center, lineHeight = 1.7.em)
                if (need != null && need.how.isNotEmpty()) HowTo(need, returned)
                if (stage == Need.NOTIFY && returned) Notice("بغير الإشعارات لا يظهر الأذان. تستطيع السماح بها من إعدادات الهاتف.")
            }
            Gap(16.dp)
            MainButton(
                when {
                    stage == WELCOME -> "ابدأ"
                    stage == PLACE && location.finding == Finding.SEARCHING -> "نبحث عن مدينتك"
                    stage == PLACE && location.finding == Finding.SWITCHED_OFF -> "شغّل الموقع"
                    stage == PLACE -> "استخدم موقعي"
                    told -> "شغّلته، التالي"
                    stage == Need.NOTIFY && returned -> "افتح الإعدادات"
                    else -> need?.yes.orEmpty()
                },
                {
                    when {
                        stage == WELCOME || told -> next()
                        stage != PLACE -> open()
                        location.finding == Finding.SWITCHED_OFF && !Locator.switchedOn(context) -> Phone.openLocation(context)
                        else -> location.start()
                    }
                },
                Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            )
            Gap(8.dp)
            SoftButton(
                when {
                    stage == WELCOME -> "سياسة الخصوصية"
                    stage == PLACE -> "اختر مدينتي بنفسي"
                    told -> "افتح الصفحة مرة أخرى"
                    else -> "ليس الآن"
                },
                {
                    when {
                        stage == WELCOME -> readingPrivacy = true
                        stage == PLACE -> choosingCity = true
                        told -> open()
                        else -> next()
                    }
                },
                Modifier.widthIn(max = 440.dp).fillMaxWidth(), 52.dp, 16.sp,
            )
        }
    }
    if (isLow()) {
        Row(Modifier.fillMaxSize().background(palette.sky)) {
            picture(Modifier.weight(0.7f).fillMaxHeight())
            words(Modifier.weight(1f).fillMaxHeight().background(palette.ground).safeDrawingPadding())
        }
    } else {
        // The words take what they need, and the picture always keeps a part of the screen.
        BoxWithConstraints(Modifier.fillMaxSize().background(palette.sky)) {
            // On a short phone what to press matters more than the picture.
            // The way past all steps stays whole above them.
            val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 72.dp
            val most = if (maxHeight < 620.dp) maxHeight - top else maxHeight * 0.76f
            Column {
                picture(Modifier.weight(1f).fillMaxWidth())
                words(
                    Modifier.fillMaxWidth().heightIn(max = most).clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(palette.ground)
                        .navigationBarsPadding(),
                )
            }
        }
    }
}

/** What to press on the page of the phone, in order. After an attempt that did not work, also where the page is. */
@Composable
fun HowTo(need: Need, returned: Boolean, failed: Boolean = returned) = Steps(need.how, Modifier.padding(top = 14.dp)) {
    if (returned) {
        val nothing = failed && need.granted(LocalContext.current) == false
        Notice(listOfNotNull("لم يُفعَّل بعد.".takeIf { nothing }, need.place?.let { "إن لم تجده، فمكانه: $it." }).joinToString(" "))
    }
}

@Composable
fun Steps(lines: List<String>, modifier: Modifier = Modifier, after: @Composable () -> Unit = {}) = Column(
    modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.card).padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    lines.forEachIndexed { i, line ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (lines.size > 1) {
                Box(Modifier.padding(top = 2.dp).size(24.dp).background(palette.ground, CircleShape), contentAlignment = Alignment.Center) {
                    Text("${i + 1}", size = 13.sp, weight = FontWeight.SemiBold, color = palette.accent)
                }
            }
            Text(line, Modifier.weight(1f), 15.sp, lineHeight = 1.6.em)
        }
    }
    after()
}

@Composable
private fun Notice(text: String) {
    if (text.isNotEmpty()) {
        Text(text, Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, FontWeight.Medium, palette.amber, lineHeight = 1.6.em)
    }
}

private fun message(finding: Finding): String? = when (finding) {
    Finding.SWITCHED_OFF -> "الموقع مطفأ في هاتفك. شغّله ثم عد إلى هنا، أو اختر مدينتك بنفسك."
    Finding.FAILED -> "لم يعرف هاتفك مكانه الآن. اختر مدينتك بنفسك، وسيتحدّث الموقع لاحقًا وحده."
    Finding.REFUSED -> "لا بأس، اختر مدينتك بنفسك وستكون المواقيت صحيحة لها."
    else -> null
}

@Composable
fun TextLink(text: String, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).pressable(onClick = onClick).padding(horizontal = 6.dp),
    contentAlignment = Alignment.Center,
) { Text(text, size = 15.sp, weight = FontWeight.Medium, color = palette.accent) }

@Composable
private fun Arch(icon: Int, modifier: Modifier) = BoxWithConstraints(modifier, contentAlignment = Alignment.TopCenter) {
    // Where only a strip is left for it, the pattern alone looks better than a tiny arch.
    if (maxHeight < 96.dp) return@BoxWithConstraints
    val gold = palette.gold
    val ground = palette.sky
    Canvas(Modifier.fillMaxSize().padding(top = 24.dp).clearAndSetSemantics {}) {
        // Two hundred and fifty units wide in the design, and lower where the screen is low.
        val unit = minOf(size.height / 372f, size.width / 390f)
        withTransform({ translate(size.width / 2 - 125f * unit, 0f); scale(unit, unit, androidx.compose.ui.geometry.Offset.Zero) }) {
            val bottom = size.height / unit + 4
            drawPath(Art.arch(0f, 0f, 250f, bottom), ground)
            drawPath(Art.arch(0f, 0f, 250f, bottom), gold, style = Stroke(1.6f))
            drawPath(Art.arch(0f, 0f, 250f, bottom, 7f), gold, alpha = 0.5f, style = Stroke(1f))
        }
    }
    Box(Modifier.fillMaxSize().padding(top = 24.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val size = minOf(132.dp, maxHeight * 0.6f)
            Box(Modifier.size(size).background(palette.ground, CircleShape), contentAlignment = Alignment.Center) { Icon(icon, size * 0.485f) }
        }
    }
}
