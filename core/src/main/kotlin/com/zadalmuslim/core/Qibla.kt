package com.zadalmuslim.core

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object Qibla {
    val KAABA = Place(21.422487, 39.826206)

    /** Degrees clockwise from true north. */
    fun bearing(from: Place): Double {
        val lat = Math.toRadians(from.latitude)
        val kaaba = Math.toRadians(KAABA.latitude)
        val east = Math.toRadians(KAABA.longitude - from.longitude)
        return degrees(atan2(sin(east), cos(lat) * tan(kaaba) - sin(lat) * cos(east)))
    }

    fun distanceKm(from: Place, to: Place = KAABA): Double {
        val a = Math.toRadians(from.latitude)
        val b = Math.toRadians(to.latitude)
        val x = sin((b - a) / 2)
        val y = sin(Math.toRadians(to.longitude - from.longitude) / 2)
        return 2 * 6371.0 * asin(sqrt(x * x + cos(a) * cos(b) * y * y))
    }

    /** Where the sun is now, for phones with no compass. Null while it is down. */
    fun sunBearing(millis: Long, from: Place): Double? {
        val days = millis / DAY_MS.toDouble() + 2_440_587.5 - 2_451_545.0
        val anomaly = Math.toRadians(357.529 + 0.98560028 * days)
        val mean = 280.459 + 0.98564736 * days
        val longitude = Math.toRadians(mean + 1.915 * sin(anomaly) + 0.020 * sin(2 * anomaly))
        val tilt = Math.toRadians(23.439 - 0.00000036 * days)
        val rightAscension = atan2(cos(tilt) * sin(longitude), cos(longitude))
        val declination = asin(sin(tilt) * sin(longitude))
        val siderealDegrees = 280.46061837 + 360.98564736629 * days + from.longitude
        val hourAngle = Math.toRadians(siderealDegrees) - rightAscension
        val lat = Math.toRadians(from.latitude)
        val altitude = asin(sin(lat) * sin(declination) + cos(lat) * cos(declination) * cos(hourAngle))
        if (Math.toDegrees(altitude) < 3) return null
        return degrees(atan2(-sin(hourAngle), tan(declination) * cos(lat) - sin(lat) * cos(hourAngle)))
    }

    /** How far to turn from [heading] to face [bearing]: above zero is right, below is left. */
    fun turn(heading: Double, bearing: Double): Double {
        val turn = (bearing - heading) % 360
        return when {
            turn > 180 -> turn - 360
            turn <= -180 -> turn + 360
            else -> turn
        }
    }

    private fun degrees(radians: Double): Double = (Math.toDegrees(radians) + 360) % 360
}
