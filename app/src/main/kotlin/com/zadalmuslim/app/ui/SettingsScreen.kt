package com.zadalmuslim.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import com.zadalmuslim.app.data.PATTERNS
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.zadalmuslim.app.BuildConfig
import com.zadalmuslim.app.R
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.Backup
import com.zadalmuslim.app.data.MushafPages
import com.zadalmuslim.app.data.Night
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.AsrRule
import com.zadalmuslim.core.Method
import kotlinx.coroutines.launch

val Method.arabic: String
    get() = when (this) {
        Method.EGYPT -> "الهيئة المصرية العامة للمساحة"
        Method.UMM_AL_QURA -> "أم القرى"
        Method.MUSLIM_WORLD_LEAGUE -> "رابطة العالم الإسلامي"
        Method.KARACHI -> "جامعة العلوم الإسلامية بكراتشي"
        Method.NORTH_AMERICA -> "الجمعية الإسلامية لأمريكا الشمالية"
        Method.TURKEY -> "رئاسة الشؤون الدينية في تركيا"
        Method.DUBAI -> "دائرة الشؤون الإسلامية في دبي"
        Method.QATAR -> "دولة قطر"
        Method.KUWAIT -> "دولة الكويت"
        Method.TUNISIA -> "وزارة الشؤون الدينية في تونس"
        Method.ALGERIA -> "وزارة الشؤون الدينية في الجزائر"
        Method.MOROCCO -> "وزارة الأوقاف في المغرب"
        Method.SOUTH_EAST_ASIA -> "ماليزيا وإندونيسيا وسنغافورة"
        Method.TEHRAN -> "معهد الجيوفيزياء بجامعة طهران"
    }

@Composable
fun SettingsScreen(settings: Settings) {
    val nav = LocalNav.current
    val change = rememberChange()
    var open by rememberSaveable { mutableStateOf("") }
    fun toggle(name: String) {
        open = if (open == name) "" else name
    }
    Page("الإعدادات", nav::back, 160.dp, actions = {}) {
        section("adhan") {
            Card {
                SettingRow("صوت الأذان", Sounds.name(settings.sound), R.drawable.ic_volume, onClick = { nav.open(Screen.SOUND) }) { Chevron() }
                SettingRow(
                    "التنبيهات", "قبل الصلاة، ومستوى الصوت، والفقاعات", R.drawable.ic_bell, amber = true,
                    onClick = { nav.open(Screen.ALERTS) },
                ) { Chevron() }
                val context = LocalContext.current
                var visits by remember { mutableIntStateOf(0) }
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { visits++ }
                val held = remember(visits) { needs(context).count { !it.optional && it.granted(context) == false } }
                SettingRow(
                    "ضبط الهاتف",
                    when (held) {
                        0 -> "ليصلك الأذان والشاشة مقفلة"
                        1 -> "بقي إذن واحد ليصلك الأذان في وقته"
                        2 -> "بقي إذنان ليصلك الأذان في وقته"
                        else -> "بقيت $held أذونات ليصلك الأذان في وقته"
                    },
                    R.drawable.ic_phone, amber = held > 0, last = true, onClick = { nav.open(Screen.PHONE) },
                ) { Chevron() }
            }
            Gap(10.dp)
        }
        section("times") {
            Card {
                SettingRow(
                    settings.home.city,
                    if (settings.followLocation) "حسب موقعك، وتتغيّر إذا سافرت" else "اخترتها بنفسك",
                    R.drawable.ic_pin, onClick = { nav.open(Screen.CITY) },
                ) { Chevron() }
                Expandable(
                    "طريقة الحساب",
                    settings.method?.arabic ?: "تلقائية: ${Method.forCountry(settings.home.country).arabic}",
                    R.drawable.ic_clock, open == "method", { toggle("method") },
                ) { Methods(settings, change) }
                SettingRow("تعديل المواقيت", "بالدقائق، لكل الصلوات", R.drawable.ic_sun, amber = true) {
                    val adjust = settings.adjustments
                    fun move(by: Int) = change { s -> s.copy(adjustments = s.adjustments.map { (it + by).coerceIn(-30, 30) }) }
                    Stepper(
                        if (adjust.toSet().size == 1) signed(adjust[0]) else "~",
                        "قدّم المواقيت دقيقة", "أخّر المواقيت دقيقة",
                        { move(-1) }.takeIf { adjust.any { it > -30 } }, { move(1) }.takeIf { adjust.any { it < 30 } },
                    )
                }
                SettingRow(
                    "مطابقة مسجدك", "اختياري، إن اختلف أذانه عن التطبيق", R.drawable.ic_mosque, onClick = { nav.open(Screen.MATCH) },
                ) { Chevron() }
                SettingRow("التاريخ الهجري", "تعديل بالأيام", R.drawable.ic_night_star, amber = true, last = true) {
                    val shift = settings.hijriShift
                    Stepper(
                        signed(shift), "قدّم التاريخ يومًا", "أخّر التاريخ يومًا",
                        { change { it.copy(hijriShift = shift - 1) } }.takeIf { shift > -2 },
                        { change { it.copy(hijriShift = shift + 1) } }.takeIf { shift < 2 },
                    )
                }
            }
            Gap(10.dp)
        }
        section("look") {
            Card {
                val dark = palette.dark
                SettingRow("الوضع الليلي", "ألوان داكنة مريحة للعين", R.drawable.ic_moon) {
                    Switch(dark, "الوضع الليلي") { on -> change { it.copy(night = if (on) Night.DARK else Night.LIGHT) } }
                }
                SettingRow("نظام 24 ساعة", "مثل 15:25 بدل 3:25 م", R.drawable.ic_clock) {
                    Switch(settings.clock24, "نظام 24 ساعة") { on -> change { it.copy(clock24 = on) } }
                }
                SettingRow("لون التطبيق", accents[settings.accent].name, R.drawable.ic_palette) { NewBadge() }
                Swatches(settings.accent) { i -> change { it.copy(accent = i) } }
                Line()
                SettingRow("النقش", "الزخرفة اللي ورا الساعة وفي خلفية الشاشات", R.drawable.ic_star) { NewBadge() }
                PatternTiles(settings.pattern) { i -> change { it.copy(pattern = i) } }
            }
            Gap(10.dp)
        }
        section("privacy") {
            Card {
                SettingRow("سياسة الخصوصية", "ما نستخدمه ولماذا", R.drawable.ic_shield, onClick = { nav.open(Screen.PRIVACY) }) { Chevron() }
                Expandable("نسخة احتياطية", "العلامات والورد والإعدادات", R.drawable.ic_cloud_up, open == "backup", { toggle("backup") }) { BackupPart() }
                Expandable("حذف بياناتي", "المدينة والمتابعة والعلامات", R.drawable.ic_trash, open == "wipe", { toggle("wipe") }) { WipePart() }
                Expandable("المصادر والتراخيص", "المصحف والأذكار والمدن والخرائط", R.drawable.ic_quran, open == "sources", { toggle("sources") }, last = true) {
                    Text(SOURCES, Modifier.padding(bottom = 14.dp), 14.sp, color = palette.muted)
                }
            }
            Text(
                "زاد المسلم ${BuildConfig.VERSION_NAME}", Modifier.fillMaxWidth().padding(top = 14.dp), 13.sp, color = palette.muted,
                align = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

fun signed(n: Int): String = if (n > 0) "+$n" else "$n"

@Composable
private fun Expandable(
    title: String, about: String, icon: Int, open: Boolean, onToggle: () -> Unit, last: Boolean = false, content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.semantics { stateDescription = if (open) "مفتوح" else "مغلق" }) {
        SettingRow(title, about, icon, last = true, onClick = onToggle) {
            Icon(R.drawable.ic_chevron_down, 20.dp, palette.accent, modifier = Modifier.turned(if (open) 180f else 0f))
        }
        AnimatedVisibility(open) { Column(Modifier.fillMaxWidth(), content = content) }
        if (!last) Line()
    }
}

@Composable
private fun Methods(settings: Settings, change: ((Settings) -> Settings) -> Unit) = Column(Modifier.padding(bottom = 10.dp)) {
    Column(Modifier.selectableGroup()) {
        Choice("تلقائية حسب البلد", settings.method == null) { change { it.copy(method = null) } }
        for (method in Method.entries) {
            Choice(method.arabic, settings.method == method) { change { it.copy(method = method) } }
        }
    }
    Line()
    Text("وقت العصر", Modifier.padding(top = 12.dp), 14.sp, FontWeight.SemiBold, palette.muted)
    Column(Modifier.selectableGroup()) {
        val hanafi = settings.asrRule == AsrRule.HANAFI
        Choice("جمهور الفقهاء: ظل الشيء مثله", !hanafi) { change { it.copy(asrRule = null) } }
        Choice("المذهب الحنفي: ظل الشيء مثلاه", hanafi) { change { it.copy(asrRule = AsrRule.HANAFI) } }
    }
}

@Composable
fun Choice(name: String, on: Boolean, about: String? = null, size: androidx.compose.ui.unit.TextUnit = 15.sp, onChoose: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 50.dp)
        .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton, onClick = onChoose).padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    Box(Modifier.size(22.dp).border(if (on) 7.dp else 2.dp, if (on) palette.accent else palette.muted, CircleShape))
    Text(name, Modifier.weight(1f), size, if (on) FontWeight.SemiBold else FontWeight.Normal)
    if (about != null) Text(about, size = 13.sp, color = palette.muted)
}

@Composable
private fun BackupPart() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { message = if (Backup.save(context, uri)) "حُفظت النسخة" else "تعذّر الحفظ في هذا المكان، اختر مكانًا آخر" }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val done = Backup.load(context, uri)
                if (done) Alarms.armAll(context)
                message = if (done) "استُرجعت علاماتك ووردك وإعداداتك" else "هذا الملف ليس نسخة من زاد المسلم"
            }
        }
    }
    fun run(open: () -> Unit) = try {
        open()
    } catch (_: android.content.ActivityNotFoundException) {
        message = "لا يوجد في هاتفك تطبيق للملفات"
    }
    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            "ملف واحد يجمع علامات المصحف والورد والمتابعة والإعدادات. احفظه في هاتفك أو في Google Drive، ثم استرجعه على هاتفك الجديد.",
            size = 14.sp, color = palette.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftButton("احفظ نسخة", { run { save.launch("نسخة زاد المسلم.json") } }, Modifier.weight(1f), background = palette.ground)
            SoftButton("استرجع نسخة", { run { load.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) } }, Modifier.weight(1f), background = palette.ground)
        }
        if (message.isNotEmpty()) Text(message, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, FontWeight.Medium, palette.accent)
    }
}

@Composable
private fun WipePart() {
    val context = LocalContext.current
    var state by remember { mutableIntStateOf(0) }
    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            if (state == 2) "حُذفت بياناتك من التطبيق." else "يُحذف كل ما حفظه التطبيق، ومعه صفحات المصحف التي نزلت. ولا يمكن استرجاع علاماتك ووردك.",
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }, 14.sp, color = palette.muted,
        )
        when (state) {
            0 -> SoftButton("احذف", { state = 1 }, Modifier.fillMaxWidth(), background = palette.ground)
            1 -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftButton("نعم، احذف الكل", {
                    context.zad.progress.wipe()
                    context.zad.settings.wipe(context)
                    // The user has seen the introduction, so only what they entered is gone.
                    context.zad.settings.update { it.copy(introDone = true) }
                    context.zad.recordings.wipe()
                    for (qalun in listOf(false, true)) MushafPages.get(context, qalun).clear()
                    Alarms.armAll(context)
                    state = 2
                }, Modifier.weight(1f), background = palette.ground, color = palette.ringEvening)
                SoftButton("لا، أبقها", { state = 0 }, Modifier.weight(1f), background = palette.ground)
            }
        }
    }
}

private const val SOURCES =
    "المصحف: رسوم مجمع الملك فهد لطباعة المصحف الشريف، روايتا حفص وقالون، عن مشروع Quran.ws.\n" +
        "البحث في الآيات: نص مجمع الملك فهد للروايتين وخطّاه، كما نشرهما للمطورين.\n" +
        "ألوان التجويد: مدوّنة أحكام التجويد من Quranpedia، وتقسيم الحروف من Quran.ws، رخصة CC BY 4.0، والألوان من اختيارنا.\n" +
        "الأذكار: حصن المسلم، مع تخريج كل ذكر.\n" +
        "أذان أحمد خلف وأذانه للفجر: تسجيلاته في github.com/nandxorandor/athan، رخصة CC BY 4.0، ضبطنا بدايتها ونهايتها وعلو صوتها.\n" +
        "أذان عاقب عزيز: تسجيله في Wikimedia Commons، رخصة CC0.\n" +
        "أذان أحمد النفيس ومشاري العفاسي ومنصور الزهراني ومصطفى أوزجان: تسجيلات Islamic Network ‏(AlAdhan)، التي أذنت بوضعها في التطبيقات، وحقوقها لأصحابها.\n" +
        "صفحات مشاهير المؤذنين: موقع إسلام ويب.\n" +
        "المدن: GeoNames، رخصة CC BY 4.0.\n" +
        "المساجد: Overture Maps Foundation، وفيها بيانات Meta وMicrosoft وFoursquare، و© المساهمون في OpenStreetMap برخصة ODbL.\n" +
        "الشوارع: OpenFreeMap، © OpenMapTiles، © المساهمون في OpenStreetMap.\n" +
        "الخطوط: IBM Plex Sans Arabic وNoto Naskh Arabic وAmiri Quran، رخصة OFL."

@Composable
fun PrivacyScreen(onBack: (() -> Unit)? = null) {
    val back = onBack ?: LocalNav.current::back
    Page("سياسة الخصوصية", back, 160.dp, actions = {}) {
        section("text") {
            for ((title, text) in PRIVACY) {
                Heading(title, Modifier.padding(top = 10.dp))
                Text(text, Modifier.padding(top = 2.dp, bottom = 8.dp), 15.sp, color = palette.muted)
            }
        }
    }
}

private val PRIVACY = listOf(
    "بياناتك على هاتفك" to "موقعك ووردك وأذكارك وعلامات المصحف محفوظة على هاتفك. لا نملك خادمًا نرسلها إليه، ولا حساب ولا إعلانات ولا بيع للبيانات.",
    "الموقع" to "نستخدم موقعك التقريبي أثناء فتح التطبيق فقط، لحساب المواقيت واتجاه القبلة. يمكنك اختيار مدينتك بنفسك بدلًا منه. وفي شاشة المساجد وحدها نطلب موقعك الدقيق لقياس المسافات، ولا نحفظه.",
    "المصحف" to "تنزل صفحات المصحف من ملفات عامة على GitHub، عبر شبكة jsDelivr أو مباشرة. فتعرف الخدمة عنوان اتصالك والصفحات التي طُلبت واسم التطبيق وإصداره. ولا نرسل إليها اسمك ولا موقعك ولا ما تحفظه في التطبيق. وما نزل يبقى على هاتفك حتى تحذفه.",
    "المساجد القريبة" to "قائمة المساجد داخل التطبيق، فالبحث يجري في هاتفك. وحين تفتح الخريطة وأنت متصل، يطلب التطبيق رسم شوارع المنطقة التي تنظر إليها من خدمة OpenFreeMap، فتعرف الخدمة تلك المنطقة وعنوان اتصالك، ولا نرسل إليها موقعك.",
    "المؤذنون" to "حين تختار مؤذنًا تُفتح لك صفحته من موقعها داخل التطبيق، فيعرف الموقع عنوان اتصالك والصفحة التي فتحتها، وله سياسته. ولا نقرأ ما تفعله في الصفحة، ونحذف ما يحفظه الموقع في التطبيق حين تغلقها. وما تحمّله أو تضيفه من تسجيلات يبقى على هاتفك، ولا نرسله إلى أحد. وتُحدَّث قائمة الصفحات من ملف عام على GitHub.",
    "الإشعارات والمنبهات" to "للأذان والتنبيه الذي يسبقه والأذكار التي تختارها. لا نرسل أي إشعار دعائي.",
    "الفقاعات" to "تظهر فقاعة الذكر فوق التطبيقات الأخرى إن سمحت بذلك. لا يقرأ التطبيق ما على شاشتك.",
    "كتم الرنين" to "إن فعّلته، يشغّل التطبيق وضع عدم الإزعاج وقت الصلاة ثم يوقفه. لا يقرأ مكالماتك ولا رسائلك.",
    "الحذف" to "احذف كل ما حفظه التطبيق من صفحة الإعدادات في أي وقت، أو بحذف التطبيق.",
)

@Composable
private fun NewBadge() = Text(
    "جديد", Modifier.clip(RoundedCornerShape(10.dp)).background(palette.tint).padding(horizontal = 9.dp, vertical = 2.dp),
    12.sp, FontWeight.SemiBold, palette.accent,
)

/** The eight colours, four to a row, each a round drop of the colour with a ring around the chosen one. */
@Composable
private fun Swatches(chosen: Int, onChoose: (Int) -> Unit) = Column(
    Modifier.fillMaxWidth().padding(bottom = 12.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    for (row in accents.indices.chunked(4)) {
        Row(Modifier.fillMaxWidth()) {
            for (i in row) {
                val accent = accents[i]
                val on = i == chosen
                Column(
                    Modifier.weight(1f).heightIn(min = 72.dp)
                        .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onChoose(i) }
                        .semantics { contentDescription = "لون ${accent.name}" },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                ) {
                    Box(
                        Modifier.size(46.dp).border(2.dp, if (on) accent.color else Color.Transparent, CircleShape).padding(5.dp)
                            .clip(CircleShape).background(Brush.linearGradient(listOf(accent.glow, accent.color))),
                        contentAlignment = Alignment.Center,
                    ) { if (on) Icon(R.drawable.ic_check, 18.dp, Color.White) }
                    Text(accent.name, size = 12.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) palette.ink else palette.muted, maxLines = 1)
                }
            }
        }
    }
}

/** The six patterns, three to a row, each drawn small on a tile of glass, in the same soft gold. */
@Composable
private fun PatternTiles(chosen: Int, onChoose: (Int) -> Unit) = Column(
    Modifier.fillMaxWidth().padding(bottom = 14.dp).selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val gold = palette.gold
    for (row in (0 until PATTERNS).chunked(3)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (i in row) {
                val on = i == chosen
                val shape = RoundedCornerShape(14.dp)
                Column(
                    Modifier.weight(1f).glass(shape).border(if (on) 2.dp else 0.dp, if (on) palette.accent else Color.Transparent, shape)
                        .selectable(on, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { onChoose(i) }
                        .semantics { contentDescription = "نقش ${Patterns.names[i]}" }
                        .padding(bottom = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.fillMaxWidth().height(58.dp).clip(shape)) {
                        val unit = 1.dp.toPx()
                        val tile = Patterns.tile(i, 34f)
                        var x = 0f
                        while (x < size.width) {
                            var y = 0f
                            while (y < size.height) {
                                withTransform({ translate(x, y); scale(unit, unit, Offset.Zero) }) {
                                    drawPath(tile.path, gold, alpha = 0.75f, style = Stroke(1f))
                                }
                                y += tile.height * unit
                            }
                            x += tile.width * unit
                        }
                    }
                    Text(Patterns.names[i], size = 12.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Normal, color = if (on) palette.accent else palette.muted, maxLines = 1)
                }
            }
        }
    }
}
