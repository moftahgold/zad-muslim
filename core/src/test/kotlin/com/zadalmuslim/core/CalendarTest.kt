package com.zadalmuslim.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class CalendarTest {
    @Test
    fun `civil dates agree with java time for 200 years`() {
        for (day in LocalDate.of(1900, 1, 1).toEpochDay()..LocalDate.of(2100, 12, 31).toEpochDay()) {
            val expected = LocalDate.ofEpochDay(day)
            val date = CivilDate.ofEpochDay(day)
            assertEquals(expected.year, date.year)
            assertEquals(expected.monthValue, date.month)
            assertEquals(expected.dayOfMonth, date.day)
            assertEquals(day, date.epochDay)
            assertEquals(expected.dayOfWeek.value % 7, date.dayOfWeek)
        }
    }

    @Test
    fun `hijri dates agree with the java umm al-qura table`() {
        for (day in LocalDate.of(1999, 4, 17).toEpochDay()..LocalDate.of(2077, 10, 1).toEpochDay()) {
            val expected = HijrahDate.from(LocalDate.ofEpochDay(day))
            val hijri = Hijri.from(CivilDate.ofEpochDay(day))
            assertEquals(expected.get(ChronoField.YEAR), hijri.year)
            assertEquals(expected.get(ChronoField.MONTH_OF_YEAR), hijri.month)
            assertEquals(expected.get(ChronoField.DAY_OF_MONTH), hijri.day)
            assertEquals(day, Hijri.toCivil(hijri.year, hijri.month, hijri.day).epochDay)
        }
    }

    @Test
    fun `hijri date outside the table does not crash`() {
        Hijri.from(CivilDate(1970, 1, 1))
        Hijri.from(CivilDate(2150, 1, 1))
    }

    @Test
    fun `wall clock times survive clock changes`() {
        for (id in listOf("Africa/Tripoli", "Europe/Paris", "Africa/Cairo", "America/New_York", "Africa/Casablanca")) {
            val zone = TimeZone.getTimeZone(id)
            for (day in LocalDate.of(2026, 1, 1).toEpochDay()..LocalDate.of(2027, 12, 31).toEpochDay()) {
                for (minute in listOf(0, 90, 150, 540, 1439)) {
                    val expected = LocalDateTime.of(LocalDate.ofEpochDay(day), java.time.LocalTime.ofSecondOfDay(minute * 60L))
                        .atZone(ZoneId.of(id)).toInstant().toEpochMilli()
                    val actual = CivilDate.ofEpochDay(day).atMinuteOfDay(minute, zone)
                    assertEquals("$id ${LocalDate.ofEpochDay(day)} $minute", expected, actual)
                }
            }
        }
    }
}
