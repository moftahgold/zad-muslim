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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.Settings

private class Step(val icon: Int, val title: String, val about: String, val yes: String, val no: String)

private val steps = listOf(
    Step(
        R.drawable.ic_pin, "مواقيت مدينتك",
        "نستخدم موقعك التقريبي أثناء فتح التطبيق للمواقيت والقبلة، ويبقى على هاتفك. قائمة المساجد محفوظة في التطبيق، ولا تُطلب من الإنترنت إلا رسوم الشوارع.",
        "استخدم موقعي", "اختر مدينتي بنفسي",
    ),
    Step(R.drawable.ic_bell, "أذان لا يفوتك", "نرسل لك الأذان والتنبيه الذي يسبقه، ولا نرسل أي إعلان.", "اسمح بالإشعارات", "ليس الآن"),
    Step(
        R.drawable.ic_alarm, "في دقيقته تمامًا", "يحتاج الأذان إلى إذن المنبهات الدقيقة. سنفتح لك إعدادات الهاتف لتفعّله.",
        "افتح الإعدادات", "ليس الآن",
    ),
    Step(
        R.drawable.ic_beads, "ذكر يمر بك", "تظهر فقاعة الذكر فوق التطبيقات الأخرى. لا يقرأ التطبيق ما على شاشتك، وتوقفها متى شئت.",
        "فعّل الفقاعات", "لا أريدها",
    ),
)

/** The first start: one permission at a time, each with its reason, and all of them can be passed. */
@Composable
fun IntroScreen(settings: Settings) {
    val context = LocalContext.current
    val change = rememberChange()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var choosingCity by rememberSaveable { mutableStateOf(false) }
    var readingPrivacy by rememberSaveable { mutableStateOf(false) }
    // Set while a system screen is open, so that coming back with the permission moves on.
    var asked by rememberSaveable { mutableStateOf(false) }

    fun finish() {
        change { it.copy(introDone = true) }
        Alarms.armAll(context)
    }

    fun next() {
        asked = false
        var to = step + 1
        // What an older phone grants by itself is not asked for.
        while (to in 1..3 && isGranted(context, to)) to++
        if (to > 3) finish() else step = to
    }

    val location = rememberLocation(onFound = ::next)
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { next() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (asked && step > 0 && isGranted(context, step)) next()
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
    BackHandler(step > 0) { step-- }

    val now = steps[step]
    val picture = @Composable { modifier: Modifier ->
        Box(modifier) {
            Box(Modifier.fillMaxSize().girih(fadeDown = false))
            Arch(now.icon, Modifier.fillMaxSize().statusBarsPadding())
        }
    }
    val words = @Composable { modifier: Modifier ->
        Column(
            modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 28.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(steps.size) { i ->
                    Box(Modifier.size(50.dp, 6.dp).background(if (i <= step) palette.button else palette.line, CircleShape))
                }
            }
            Column(Modifier.widthIn(max = 440.dp).heightIn(min = 168.dp).padding(top = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Heading(now.title, size = 28.sp, align = TextAlign.Center)
                Text(message(location.finding, step) ?: now.about, Modifier.padding(top = 6.dp), 16.sp, color = palette.muted, align = TextAlign.Center, lineHeight = 1.75.em)
            }
            Gap(16.dp)
            MainButton(
                when {
                    step == 0 && location.finding == Finding.SEARCHING -> "نبحث عن مدينتك"
                    step == 0 && location.finding == Finding.SWITCHED_OFF -> "شغّل الموقع"
                    else -> now.yes
                },
                {
                    when (step) {
                        0 -> if (location.finding == Finding.SWITCHED_OFF && !com.zadalmuslim.app.data.Locator.switchedOn(context)) {
                            Phone.openLocation(context)
                        } else {
                            location.start()
                        }
                        1 -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            asked = true
                            Phone.openNotifications(context)
                        }
                        2 -> {
                            asked = true
                            Phone.openExact(context)
                        }
                        3 -> {
                            asked = true
                            Phone.openFloat(context)
                        }
                    }
                },
                Modifier.widthIn(max = 440.dp).fillMaxWidth(),
            )
            Gap(10.dp)
            SoftButton(now.no, { if (step == 0) choosingCity = true else next() }, Modifier.widthIn(max = 440.dp).fillMaxWidth(), 54.dp, 16.sp)
            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                TextLink("سياسة الخصوصية") { readingPrivacy = true }
                TextLink("تخطَّ الكل", ::finish)
            }
        }
    }
    if (isLow()) {
        Row(Modifier.fillMaxSize().background(palette.sky)) {
            picture(Modifier.weight(0.8f).fillMaxHeight())
            words(Modifier.weight(1f).fillMaxHeight().background(palette.ground).safeDrawingPadding())
        }
    } else {
        // The words take what they need, and the picture always keeps a part of the screen.
        BoxWithConstraints(Modifier.fillMaxSize().background(palette.sky)) {
            val most = maxHeight * 0.78f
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

private fun isGranted(context: android.content.Context, step: Int): Boolean = when (step) {
    1 -> Phone.canNotify(context)
    2 -> Phone.canBeExact(context)
    3 -> Phone.canFloat(context)
    else -> false
}

@Composable
private fun message(finding: Finding, step: Int): String? = if (step != 0) null else when (finding) {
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
private fun Arch(icon: Int, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.TopCenter) {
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
