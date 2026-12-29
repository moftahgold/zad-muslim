package com.zadalmuslim.core

import com.batoulapps.adhan.CalculationMethod
import com.batoulapps.adhan.Coordinates
import com.batoulapps.adhan.HighLatitudeRule
import com.batoulapps.adhan.Madhab
import com.batoulapps.adhan.PrayerTimes
import com.batoulapps.adhan.data.DateComponents
import java.util.TimeZone
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCalculatorTest {
    private val tripoli = TimeZone.getTimeZone("Africa/Tripoli")
    private val benghazi = Place(32.1167, 20.0667)

    private fun clock(times: DayTimes, zone: TimeZone) = Prayer.entries.map { minuteOfDay(times[it], zone) }
        .joinToString(" ") { "%d:%02d".format(it / 60, it % 60) }

    @Test
    fun `benghazi matches the approved design`() {
        val times = PrayerCalculator.timesFor(CivilDate(2026, 12, 28), benghazi, CalculationSettings(Method.EGYPT))
        assertEquals("6:05 7:39 12:42 15:25 17:43 19:08", clock(times, tripoli))
    }

    /** The times that the Turkish Presidency of Religious Affairs prints for Istanbul (Sariyer). */
    @Test
    fun `istanbul agrees with the official calendar`() {
        val printed = mapOf(
            CivilDate(2026, 12, 29) to "6:49 8:21 13:11 15:30 17:50 19:17",
            CivilDate(2027, 1, 3) to "6:50 8:22 13:13 15:33 17:54 19:21",
        )
        for ((date, official) in printed) {
            val ours = clock(PrayerCalculator.timesFor(date, Place(41.1669, 29.0572), CalculationSettings(Method.TURKEY)), TimeZone.getTimeZone("Europe/Istanbul"))
            println("$date ours $ours, printed $official")
            fun minutes(row: String) = row.split(' ').map { it.split(':').let { (h, m) -> h.toInt() * 60 + m.toInt() } }
            val off = minutes(ours).zip(minutes(official)) { a, b -> abs(a - b) }
            assertTrue("$date ours $ours, printed $official", off.all { it <= 2 })
        }
    }

    /** An independent, widely used library is the referee: every method, many places, a whole year. */
    @Test
    fun `agrees with the adhan library within one minute`() {
        val methods = mapOf(
            Method.EGYPT to CalculationMethod.EGYPTIAN,
            Method.UMM_AL_QURA to CalculationMethod.UMM_AL_QURA,
            Method.MUSLIM_WORLD_LEAGUE to CalculationMethod.MUSLIM_WORLD_LEAGUE,
            Method.KARACHI to CalculationMethod.KARACHI,
            Method.NORTH_AMERICA to CalculationMethod.NORTH_AMERICA,
            Method.DUBAI to CalculationMethod.DUBAI,
            Method.QATAR to CalculationMethod.QATAR,
            Method.KUWAIT to CalculationMethod.KUWAIT,
        )
        val places = listOf(
            benghazi, Place(32.8872, 13.1913), Place(21.4225, 39.8262), Place(30.0444, 31.2357), Place(41.0082, 28.9784),
            Place(24.8607, 67.0011), Place(-33.8688, 151.2093), Place(-6.2088, 106.8456), Place(40.7128, -74.0060),
            Place(0.0, 0.0), Place(27.0377, 14.4283),
        )
        var worst = 0L
        for ((ours, theirs) in methods) for (place in places) for (rule in AsrRule.entries) for (day in 0..364 step 5) {
            val date = CivilDate(2027, 1, 1).plusDays(day)
            val params = theirs.parameters.apply {
                madhab = if (rule == AsrRule.HANAFI) Madhab.HANAFI else Madhab.SHAFI
                highLatitudeRule = HighLatitudeRule.MIDDLE_OF_THE_NIGHT
            }
            val expected = PrayerTimes(Coordinates(place.latitude, place.longitude), DateComponents(date.year, date.month, date.day), params)
            val actual = PrayerCalculator.timesFor(date, place, CalculationSettings(ours, rule))
            val pairs = listOf(expected.fajr, expected.sunrise, expected.dhuhr, expected.asr, expected.maghrib, expected.isha)
            for (prayer in Prayer.entries) {
                val ramadanIsha = ours == Method.UMM_AL_QURA && prayer == Prayer.ISHA && Hijri.from(date).month == Hijri.RAMADAN
                val difference = abs(pairs[prayer.ordinal].time - actual[prayer]) / MINUTE_MS - if (ramadanIsha) 30 else 0
                worst = maxOf(worst, difference)
                assertTrue("$ours $place $date $prayer differs by $difference min", difference <= 1)
            }
        }
        println("largest difference: $worst min")
    }

    @Test
    fun `times are in order everywhere on earth, every week of the year`() {
        for (method in Method.entries) for (latitude in -89..89 step 4) for (day in 0..364 step 7) {
            val date = CivilDate(2027, 1, 1).plusDays(day)
            val times = PrayerCalculator.timesFor(date, Place(latitude.toDouble(), 25.0), CalculationSettings(method))
            for (i in 1 until Prayer.entries.size) {
                val earlier = Prayer.entries[i - 1]
                val later = Prayer.entries[i]
                assertTrue("$method $latitude $date $earlier..$later $times", times[earlier] < times[later])
            }
        }
    }

    @Test
    fun `adjustments move only their own time`() {
        val date = CivilDate(2026, 12, 28)
        val plain = PrayerCalculator.timesFor(date, benghazi, CalculationSettings(Method.EGYPT))
        val moved = PrayerCalculator.timesFor(date, benghazi, CalculationSettings(Method.EGYPT, adjustments = listOf(0, 0, 0, 2, -3, 0)))
        assertEquals(listOf(0L, 0L, 0L, 2L, -3L, 0L), Prayer.entries.map { (moved[it] - plain[it]) / MINUTE_MS })
    }

    @Test
    fun `countries get their own method`() {
        assertEquals(Method.EGYPT, Method.forCountry("ly"))
        assertEquals(Method.UMM_AL_QURA, Method.forCountry("SA"))
        assertEquals(Method.TURKEY, Method.forCountry("TR"))
        assertEquals(Method.MUSLIM_WORLD_LEAGUE, Method.forCountry("FR"))
        assertEquals(Method.MUSLIM_WORLD_LEAGUE, Method.forCountry(""))
        assertEquals(AsrRule.HANAFI, Method.asrRuleFor("pk"))
    }

    @Test
    fun `qibla from known cities`() {
        assertEquals(116.0, Qibla.bearing(benghazi), 1.0)
        assertEquals(2288.0, Qibla.distanceKm(benghazi), 5.0)
        assertEquals(118.99, Qibla.bearing(Place(51.5074, -0.1278)), 0.2)
        assertEquals(58.48, Qibla.bearing(Place(40.7128, -74.0060)), 0.2)
        assertEquals(295.15, Qibla.bearing(Place(-6.2088, 106.8456)), 0.3)
        assertEquals(30.0, Qibla.turn(350.0, 20.0), 1e-9)
        assertEquals(-30.0, Qibla.turn(20.0, 350.0), 1e-9)
    }

    @Test
    fun `the sun is south at noon and gone at night`() {
        val date = CivilDate(2026, 12, 28)
        val times = PrayerCalculator.timesFor(date, benghazi, CalculationSettings(Method.EGYPT))
        assertEquals(180.0, Qibla.sunBearing(times[Prayer.DHUHR] - MINUTE_MS, benghazi)!!, 0.7)
        assertTrue(Qibla.sunBearing(times[Prayer.ASR], benghazi)!! in 220.0..235.0)
        assertEquals(null, Qibla.sunBearing(times[Prayer.ISHA], benghazi))
    }
}
