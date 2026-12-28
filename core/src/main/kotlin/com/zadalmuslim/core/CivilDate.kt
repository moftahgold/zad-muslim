package com.zadalmuslim.core

import java.util.TimeZone

const val MINUTE_MS = 60_000L
const val DAY_MS = 86_400_000L

/**
 * A calendar day with no time zone. Written by hand instead of java.time because java.time is
 * missing below Android 8, and the app runs from Android 6.
 */
data class CivilDate(val year: Int, val month: Int, val day: Int) : Comparable<CivilDate> {

    /** Days since 1970-01-01. */
    val epochDay: Long
        get() {
            val y = if (month <= 2) year - 1L else year.toLong()
            val era = Math.floorDiv(y, 400L)
            val yearOfEra = y - era * 400
            val shifted = (month + 9) % 12
            val dayOfYear = (153 * shifted + 2) / 5 + day - 1
            val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
            return era * 146_097 + dayOfEra - 719_468
        }

    /** 0 is Sunday, 4 is Thursday, 5 is Friday. */
    val dayOfWeek: Int get() = Math.floorMod(epochDay + 4, 7L).toInt()

    val isFriday: Boolean get() = dayOfWeek == 5

    fun plusDays(days: Int): CivilDate = ofEpochDay(epochDay + days)

    override fun compareTo(other: CivilDate): Int = epochDay.compareTo(other.epochDay)

    companion object {
        fun ofEpochDay(epochDay: Long): CivilDate {
            val z = epochDay + 719_468
            val era = Math.floorDiv(z, 146_097L)
            val dayOfEra = z - era * 146_097
            val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
            val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
            val shifted = (5 * dayOfYear + 2) / 153
            val day = (dayOfYear - (153 * shifted + 2) / 5 + 1).toInt()
            val month = (if (shifted < 10) shifted + 3 else shifted - 9).toInt()
            val year = (yearOfEra + era * 400 + if (month <= 2) 1 else 0).toInt()
            return CivilDate(year, month, day)
        }

        /** The day it is at [millis] on a clock in [zone]. */
        fun at(millis: Long, zone: TimeZone): CivilDate =
            ofEpochDay(Math.floorDiv(millis + zone.getOffset(millis), DAY_MS))
    }
}

/**
 * Turns a wall clock time in [zone] into an instant. When the clock goes back and a time happens
 * twice this is the first one; when it goes forward and a time is skipped, the time moves with it.
 */
fun CivilDate.atMinuteOfDay(minute: Int, zone: TimeZone): Long {
    val local = epochDay * DAY_MS + minute * MINUTE_MS
    val before = zone.getOffset(local - DAY_MS)
    val after = zone.getOffset(local + DAY_MS)
    val first = local - before
    val second = local - after
    return when {
        zone.getOffset(first) == before -> first
        zone.getOffset(second) == after -> second
        else -> first
    }
}

/** Minutes since midnight on a clock in [zone]. */
fun minuteOfDay(millis: Long, zone: TimeZone): Int =
    (Math.floorMod(millis + zone.getOffset(millis), DAY_MS) / MINUTE_MS).toInt()
