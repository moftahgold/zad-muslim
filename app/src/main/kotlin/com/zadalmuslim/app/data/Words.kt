package com.zadalmuslim.app.data

import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Hijri
import com.zadalmuslim.core.HijriDate
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Prayer
import com.zadalmuslim.core.minuteOfDay
import java.util.TimeZone

/** Arabic names, dates and counted nouns. */
object Words {
    val Prayer.arabic: String
        get() = when (this) {
            Prayer.FAJR -> "الفجر"
            Prayer.SUNRISE -> "الشروق"
            Prayer.DHUHR -> "الظهر"
            Prayer.ASR -> "العصر"
            Prayer.MAGHRIB -> "المغرب"
            Prayer.ISHA -> "العشاء"
        }

    val weekdays = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

    private val hijriMonths = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
    )

    private val months = listOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
    )

    fun weekday(date: CivilDate): String = weekdays[date.dayOfWeek]

    fun hijriMonth(month: Int): String = hijriMonths[month - 1]

    fun hijri(date: HijriDate): String = "${date.day} ${hijriMonths[date.month - 1]} ${date.year}"

    fun hijri(date: CivilDate, shift: Int): String = "${weekday(date)} ${hijri(Hijri.from(date, shift))}"

    fun civil(date: CivilDate): String = "${date.day} ${months[date.month - 1]} ${date.year}"

    fun dayAndMonth(date: CivilDate): String = "${date.day} ${months[date.month - 1]}"

    /** 5:43 م, or 17:43. */
    fun clock(at: Long, zone: TimeZone, h24: Boolean): String = clock(minuteOfDay(at, zone), h24)

    fun clock(minute: Int, h24: Boolean): String =
        bareClock(minute, h24) + if (h24) "" else if (minute < 720) " ص" else " م"

    fun bareClock(minute: Int, h24: Boolean): String {
        val hour = minute / 60
        val minutes = (minute % 60).toString().padStart(2, '0')
        return if (h24) "${hour.toString().padStart(2, '0')}:$minutes" else "${if (hour % 12 == 0) 12 else hour % 12}:$minutes"
    }

    fun minutes(n: Int): String = counted(n, "دقيقة", "دقيقتان", "دقائق", "دقيقة")

    /** Arabic counts: one, two, 3 to 10 take the plural, and from 11 the singular comes back. */
    fun counted(n: Int, one: String, two: String, few: String, many: String): String = when {
        n == 1 -> one
        n == 2 -> two
        n % 100 in 3..10 -> "$n $few"
        else -> "$n $many"
    }

    /** "بقيت 5 دقائق على أذان المغرب" */
    fun leadTitle(prayer: Prayer, left: Long): String {
        val n = ((left + MINUTE_MS / 2) / MINUTE_MS).toInt().coerceAtLeast(1)
        return "بقيت ${minutes(n)} على ${if (prayer == Prayer.SUNRISE) "الشروق" else "أذان ${prayer.arabic}"}"
    }

    /** The length of a recording, such as 2:21. Empty when it is not known. */
    fun length(ms: Int): String = if (ms <= 0) "" else "%d:%02d".format(java.util.Locale.ROOT, ms / 60_000, ms / 1000 % 60)
}
