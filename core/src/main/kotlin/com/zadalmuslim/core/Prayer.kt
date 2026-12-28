package com.zadalmuslim.core

/** The six times shown in the app. Sunrise is a time, not a prayer. */
enum class Prayer {
    FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA;

    val isPrayer: Boolean get() = this != SUNRISE

    companion object {
        val prayers: List<Prayer> = entries.filter { it.isPrayer }
    }
}

enum class AsrRule(val shadow: Int) {
    /** Shafi'i, Maliki and Hanbali: the shadow equals the object. */
    MAJORITY(1),

    /** Hanafi: the shadow is twice the object. */
    HANAFI(2),
}

data class Place(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "latitude $latitude" }
        require(longitude in -180.0..180.0) { "longitude $longitude" }
    }
}

/** Prayer times of one day, as instants, so they stay right whatever zone the phone is in. */
class DayTimes(val date: CivilDate, private val millis: LongArray) {
    init {
        require(millis.size == Prayer.entries.size)
    }

    operator fun get(prayer: Prayer): Long = millis[prayer.ordinal]

    override fun toString(): String = "$date ${millis.toList()}"
}
