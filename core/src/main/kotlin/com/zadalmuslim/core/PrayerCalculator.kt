package com.zadalmuslim.core

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

data class CalculationSettings(
    val method: Method,
    val asrRule: AsrRule = AsrRule.MAJORITY,
    /** Minutes the user adds to each time, in the order of [Prayer]. */
    val adjustments: List<Int> = List(Prayer.entries.size) { 0 },
)

/**
 * Prayer times from the position of the sun. Everything happens on the phone, so it works in
 * airplane mode, and for any place and any day.
 */
object PrayerCalculator {

    fun timesFor(date: CivilDate, place: Place, settings: CalculationSettings): DayTimes {
        val sky = usableSky(date, place)
        val method = settings.method

        val noon = sky.transit()
        val sunrise = sky.hourAt(HORIZON, 6.0, before = true)!!
        val sunset = sky.hourAt(HORIZON, 18.0, before = false)!!
        val asr = sky.asr(settings.asrRule)
        val night = 24 - (sunset - sunrise)

        val fajrLimit = night * nightPortion(method.fajrAngle, place)
        val fajr = sky.hourAt(-method.fajrAngle, 5.0, before = true)
            ?.takeIf { sunrise - it <= fajrLimit }
            ?: (sunrise - fajrLimit)

        val maghrib = if (method.maghribAngle > 0) {
            sky.hourAt(-method.maghribAngle, 18.0, before = false) ?: sunset
        } else {
            sunset
        }

        val isha = if (method.ishaMinutes > 0) {
            maghrib + ishaMinutes(method, date) / 60.0
        } else {
            val limit = night * nightPortion(method.ishaAngle, place)
            sky.hourAt(-method.ishaAngle, 18.0, before = false)
                ?.takeIf { it - sunset <= limit }
                ?: (sunset + limit)
        }

        val midnightUtc = date.epochDay * DAY_MS
        val hours = doubleArrayOf(fajr, sunrise, noon, asr, maghrib, isha)
        val minutes = LongArray(hours.size) { i -> (hours[i] * 60 - place.longitude * 4).roundToLong() + method.offsets[i] }
        // Near the poles the sun barely clears the horizon and times can fall on the same minute.
        for (i in 1 until minutes.size) minutes[i] = maxOf(minutes[i], minutes[i - 1] + SMALLEST_GAP)
        return DayTimes(
            date,
            LongArray(minutes.size) { i -> midnightUtc + (minutes[i] + settings.adjustments[i]) * MINUTE_MS },
        )
    }

    /** Umm al-Qura prays Isha two hours after Maghrib in Ramadan. */
    private fun ishaMinutes(method: Method, date: CivilDate): Int =
        if (method == Method.UMM_AL_QURA && Hijri.from(date).month == Hijri.RAMADAN) 120 else method.ishaMinutes

    /**
     * Far from the equator twilight can last all night. Fajr and Isha are then kept within a share
     * of the night: a seventh above 48 degrees, otherwise the middle of the night.
     */
    private fun nightPortion(angle: Double, place: Place): Double =
        if (abs(place.latitude) > 48.0) minOf(1.0 / 7, angle / 60) else 0.5

    /** Where the sun does not rise or set that day, uses the nearest latitude where it does. */
    private fun usableSky(date: CivilDate, place: Place): Sky {
        var latitude = place.latitude
        while (true) {
            val sky = Sky(date, latitude, place.longitude)
            val rises = sky.hourAt(HORIZON, 6.0, before = true)
            val sets = sky.hourAt(HORIZON, 18.0, before = false)
            if (rises != null && sets != null && sets - rises in 1.0..23.0) return sky
            latitude -= if (latitude > 0) 0.5 else -0.5
        }
    }

    private const val HORIZON = -0.833
    private const val SMALLEST_GAP = 5L

    /** The sun over one place on one day. Hours are local solar hours, before the longitude is applied. */
    private class Sky(date: CivilDate, private val latitude: Double, longitude: Double) {
        private val start = date.epochDay + 2_440_587.5 - 2_451_545.0 - longitude / 360

        private fun sun(hour: Double): Sun {
            val days = start + hour / 24
            val anomaly = 357.529 + 0.98560028 * days
            val mean = 280.459 + 0.98564736 * days
            val longitude = mean + 1.915 * sinD(anomaly) + 0.020 * sinD(2 * anomaly)
            val tilt = 23.439 - 0.00000036 * days
            val rightAscension = atan2(cosD(tilt) * sinD(longitude), cosD(longitude)).deg() / 15
            var equation = mean / 15 - rightAscension
            equation -= 24 * floor(equation / 24)
            if (equation > 12) equation -= 24
            return Sun(asin(sinD(tilt) * sinD(longitude)).deg(), equation)
        }

        private fun noon(hour: Double): Double = 12 - sun(hour).equation

        fun transit(): Double = noon(12.0)

        /** When the sun stands at [altitude] degrees, or null if it never does that day. */
        fun hourAt(altitude: Double, guess: Double, before: Boolean): Double? {
            var hour = guess
            repeat(3) {
                val declination = sun(hour).declination
                val cosine = (sinD(altitude) - sinD(latitude) * sinD(declination)) /
                    (cosD(latitude) * cosD(declination))
                if (cosine !in -1.0..1.0) return null
                val arc = acos(cosine).deg() / 15
                hour = noon(hour) + if (before) -arc else arc
            }
            return hour
        }

        fun asr(rule: AsrRule): Double {
            var hour = 15.0
            repeat(3) {
                val zenith = abs(latitude - sun(hour).declination)
                val altitude = atan(1 / (rule.shadow + tan(Math.toRadians(zenith)))).deg()
                hour = hourAtOnce(altitude, hour)
            }
            return hour
        }

        private fun hourAtOnce(altitude: Double, hour: Double): Double {
            val declination = sun(hour).declination
            val cosine = (sinD(altitude) - sinD(latitude) * sinD(declination)) /
                (cosD(latitude) * cosD(declination))
            return noon(hour) + acos(cosine.coerceIn(-1.0, 1.0)).deg() / 15
        }
    }

    private class Sun(val declination: Double, val equation: Double)

    private fun sinD(degrees: Double) = sin(Math.toRadians(degrees))
    private fun cosD(degrees: Double) = cos(Math.toRadians(degrees))
    private fun Double.deg() = Math.toDegrees(this)
}
