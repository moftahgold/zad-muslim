package com.zadalmuslim.core

data class HijriDate(val year: Int, val month: Int, val day: Int)

/**
 * The Umm al-Qura calendar for 1420 to 1500 (1999 to 2077). It is a table, not a formula, so the
 * month lengths are stored: three hex digits a year, one bit a month, set when the month has 30 days.
 */
object Hijri {
    const val RAMADAN = 9
    private const val FIRST_YEAR = 1420
    private const val FIRST_EPOCH_DAY = 10_698L
    private const val TABLE =
        "bd2bc4b89a9552d5adb6a6d4dc9d92aa69562ae56d36ab55aaa94d49d95d2ba5b55aad55a9a92e26e55dada6d46" +
            "a5b27a4d4ad56db5a754f49e92d26a563566b5baab92b2568ba9b55aada5b4da9b52a9a536276575af26d46a9555" +
            "2ad4bd9ba574b69b52a9552da5d4daad96b2e95e2ac9692eaad56ad65d4a"

    private val monthStarts: LongArray = run {
        val months = TABLE.length / 3 * 12
        val starts = LongArray(months + 1)
        starts[0] = FIRST_EPOCH_DAY
        for (i in 0 until months) {
            val bits = TABLE.substring(i / 12 * 3, i / 12 * 3 + 3).toInt(16)
            starts[i + 1] = starts[i] + if (bits shr (i % 12) and 1 == 1) 30 else 29
        }
        starts
    }

    /** [shift] is the days the user moves the calendar by, to follow the moon sighting of their country. */
    fun from(date: CivilDate, shift: Int = 0): HijriDate {
        val day = (date.epochDay + shift).coerceIn(monthStarts.first(), monthStarts.last() - 1)
        var i = monthStarts.binarySearch(day)
        if (i < 0) i = -i - 2
        return HijriDate(FIRST_YEAR + i / 12, i % 12 + 1, (day - monthStarts[i]).toInt() + 1)
    }

    fun monthLength(year: Int, month: Int): Int {
        val i = index(year, month)
        return (monthStarts[i + 1] - monthStarts[i]).toInt()
    }

    fun toCivil(year: Int, month: Int, day: Int, shift: Int = 0): CivilDate =
        CivilDate.ofEpochDay(monthStarts[index(year, month)] + day - 1 - shift)

    /** The Ramadan that is running or comes next. */
    fun ramadanYear(date: CivilDate, shift: Int = 0): Int {
        val today = from(date, shift)
        return if (today.month > RAMADAN) today.year + 1 else today.year
    }

    private fun index(year: Int, month: Int): Int {
        require(month in 1..12) { "month $month" }
        val i = (year - FIRST_YEAR) * 12 + month - 1
        require(i in 0 until monthStarts.size - 1) { "year $year is outside the table" }
        return i
    }
}
