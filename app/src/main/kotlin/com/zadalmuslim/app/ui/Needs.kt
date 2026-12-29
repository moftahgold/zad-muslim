package com.zadalmuslim.app.ui

import android.content.Context
import android.os.Build
import androidx.annotation.DrawableRes
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Phone

/** One thing the phone has to allow, with its reason and what to press on the page that opens. */
class Need(
    val key: String,
    @DrawableRes val icon: Int,
    /** Alone on a screen at the first start. */
    val title: String,
    val about: String,
    val yes: String,
    /** In the list of all of them. */
    val name: String,
    val short: String,
    val how: List<String> = emptyList(),
    /** Where the page is, for phones on which the button opens another one. */
    val place: String? = null,
    /** The adhan comes on time without it. */
    val optional: Boolean = false,
    /** Null where no phone tells. */
    val granted: (Context) -> Boolean?,
    val open: (Context) -> Unit,
) {
    companion object {
        const val NOTIFY = "notify"
        const val FLOAT = "float"
        const val SILENCE = "silence"
    }
}

/** Everything this phone can hold back. An older phone asks for less, and some makers add rules of their own. */
fun needs(context: Context): List<Need> = buildList {
    val maker = Phone.maker()
    add(
        Need(
            Need.NOTIFY, R.drawable.ic_bell, "أذان لا يفوتك", "نرسل لك الأذان والتنبيه الذي يسبقه، ولا نرسل أي إعلان.", "اسمح بالإشعارات",
            "الإشعارات", "ليظهر الأذان على شاشة القفل", granted = Phone::canNotify, open = Phone::openNotifications,
        ),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(
        Need(
            "exact", R.drawable.ic_alarm, "في دقيقته تمامًا", "يؤخّر الهاتف التنبيهات ليوفّر البطارية. إذن المنبهات يجعل الأذان يأتي في وقته.", "اسمح بالمنبهات",
            "المنبهات الدقيقة", "ليأتي الأذان في دقيقته", listOf("شغّل الزر في الصفحة التي تُفتح، ثم عد إلى هنا."),
            granted = Phone::canBeExact, open = Phone::openExact,
        ),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) add(
        Need(
            "lock", R.drawable.ic_lock, "يظهر والهاتف مقفل", "تُفتح شاشة الأذان وحدها وقت الصلاة، وفيها المؤذن ومستوى الصوت وزر الإيقاف.", "اسمح بشاشة الأذان",
            "شاشة الأذان والهاتف مقفل", "لتُفتح وحدها وقت الأذان", listOf("شغّل الزر في الصفحة التي تُفتح، ثم عد إلى هنا."),
            granted = Phone::canOpenOverLock, open = Phone::openOverLock,
        ),
    )
    maker?.overLock?.let { over ->
        add(
            Need(
                "makerLock", R.drawable.ic_lock, "يظهر والهاتف مقفل", "هواتف ${maker.name} لها إذن خاص بها لفتح شاشة الأذان فوق شاشة القفل.", "افتح الأذونات",
                "الظهور على شاشة القفل", "إذن خاص بهواتف ${maker.name}", over.how, "صفحة التطبيق في الإعدادات، ثم «أذونات أخرى»",
                granted = { null }, open = Phone::openMakerOverLock,
            ),
        )
    }
    add(
        Need(
            "battery", R.drawable.ic_battery, "لا يوقفه توفير البطارية", "ينام التطبيق حين تُطفأ الشاشة، فقد يتأخر الأذان. استثنِه من توفير البطارية، وأثره عليها قليل.", "افتح إعدادات البطارية",
            "قيود البطارية", "أوقفها لهذا التطبيق",
            maker?.battery ?: listOf("اختر «كل التطبيقات» من أعلى القائمة.", "اضغط زاد المسلم، ثم اختر «عدم التحسين»."),
            "ابحث في إعدادات الهاتف عن «تحسين البطارية»", granted = Phone::isFreeOfBatteryLimits, open = Phone::openBattery,
        ),
    )
    if (maker != null) add(
        Need(
            "autostart", R.drawable.ic_phone, "خاص بهواتف ${maker.name}", maker.why, "افتح الصفحة",
            maker.rule, "ليعمل والشاشة مطفأة وبعد إعادة التشغيل", maker.how, maker.place, granted = { null }, open = Phone::openAutostart,
        ),
    )
    add(
        Need(
            Need.FLOAT, R.drawable.ic_beads, "ذكر يمر بك", "تظهر فقاعة الذكر فوق التطبيقات الأخرى. لا يقرأ التطبيق ما على شاشتك، وتوقفها متى شئت.", "فعّل الفقاعات",
            "فقاعات الأذكار", "لتظهر فوق التطبيقات الأخرى",
            listOf("ابحث عن زاد المسلم في القائمة.", "شغّل زر الظهور فوق التطبيقات.") + if (Phone.isHeldBack(context)) {
                listOf("إن قال الهاتف إنه إعداد محظور، فافتح صفحة التطبيق في الإعدادات، ثم النقاط الثلاث، ثم «السماح بالإعدادات المحظورة».")
            } else {
                emptyList()
            },
            optional = true, granted = Phone::canFloat, open = Phone::openFloat,
        ),
    )
    add(
        Need(
            Need.SILENCE, R.drawable.ic_volume_off, "", "", "", "كتم الرنين وقت الصلاة", "إن أردت أن يصمت هاتفك وأنت تصلي",
            optional = true, granted = Phone::canSilence, open = Phone::openSilence,
        ),
    )
}
