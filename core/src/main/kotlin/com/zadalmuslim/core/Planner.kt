package com.zadalmuslim.core

import java.util.TimeZone

/** Everything the user can set that decides when the phone speaks up. */
data class AlertSettings(
    /** Which of the six times ring, in the order of [Prayer]. */
    val bells: List<Boolean> = listOf(true, false, true, true, true, true),
    /** Minutes of warning before each time, in the order of [Prayer]. Zero is none. */
    val leads: List<Int> = listOf(10, 0, 10, 10, 10, 10),
    val morning: Boolean = true,
    /** Minutes after Fajr, so that the reminder follows the seasons. */
    val morningAfterFajr: Int = 30,
    val evening: Boolean = true,
    val eveningAfterAsr: Int = 75,
    val hourly: Boolean = false,
    val kahf: Boolean = true,
    val kahfMinute: Int = 9 * 60,
    val salawat: Boolean = true,
    val silence: Boolean = false,
    val silenceAfter: Int = 10,
    val silenceFor: Int = 20,
    /** An alarm before Fajr on the days of Ramadan. */
    val suhoor: Boolean = false,
    val suhoorBefore: Int = 60,
) {
    companion object {
        val LEAD_RANGE = 0..60
        val MORNING_RANGE = 5..330
        val EVENING_RANGE = 5..300
        val KAHF_RANGE = 360..1020
        val SILENCE_AFTER_RANGE = 0..30
        val SILENCE_FOR_RANGE = 10..60
        val SUHOOR_RANGE = 15..120
        const val FRIDAY_SILENCE = 60
    }
}

enum class EventType {
    LEAD, ADHAN, MORNING, EVENING, HOURLY, KAHF, SALAWAT, SILENCE_ON, SILENCE_OFF, NEW_DAY, SUHOOR,
}

/**
 * One moment at which the app must wake. [id] is the same each time the same event is planned, so
 * planning again replaces an alarm instead of adding a second one.
 */
data class Event(val type: EventType, val at: Long, val date: CivilDate, val slot: Int, val until: Long = 0) {
    val prayer: Prayer? get() = when (type) {
        EventType.LEAD, EventType.ADHAN, EventType.SILENCE_ON, EventType.SILENCE_OFF -> Prayer.entries[slot]
        else -> null
    }

    val id: Int get() = type.ordinal * 10_000 + (date.epochDay % CYCLE).toInt() * 100 + slot

    companion object {
        /** Days before an id is used again. Longer than any plan. */
        const val CYCLE = 5L
    }
}

class Planner(
    private val place: Place,
    private val zone: TimeZone,
    private val calculation: CalculationSettings,
    private val alerts: AlertSettings,
    private val hijriShift: Int = 0,
) {
    private val cache = HashMap<CivilDate, DayTimes>()

    fun times(date: CivilDate): DayTimes =
        cache.getOrPut(date) { PrayerCalculator.timesFor(date, place, calculation) }

    /** Every event after [now] and up to [hours] ahead, soonest first. */
    fun plan(now: Long, hours: Int = 48): List<Event> {
        val end = now + hours * 60 * MINUTE_MS
        val today = CivilDate.at(now, zone)
        return (-1..hours / 24 + 1)
            .flatMap { eventsOf(today.plusDays(it)) }
            .filter { it.at in (now + 1)..end }
            .sortedBy { it.at }
    }

    /** The next prayer, sunrise left out. */
    fun next(now: Long): Pair<Prayer, Long> {
        val today = CivilDate.at(now, zone)
        for (day in -1..2) {
            val times = times(today.plusDays(day))
            for (prayer in Prayer.prayers) if (times[prayer] > now) return prayer to times[prayer]
        }
        error("no prayer in the next two days")
    }

    /** The prayer whose time it is now, and when that began. */
    fun current(now: Long): Pair<Prayer, Long> {
        val today = CivilDate.at(now, zone)
        return (1 downTo -2).asSequence()
            .map { times(today.plusDays(it)) }
            .flatMap { day -> Prayer.prayers.asReversed().asSequence().map { it to day[it] } }
            .first { it.second <= now }
    }

    /** An adhan that passed while the phone was off, if it is still worth telling. */
    fun missedAdhan(now: Long, lastHandled: Long): Event? {
        val today = CivilDate.at(now, zone)
        return (-1..0).flatMap { eventsOf(today.plusDays(it)) }
            .filter { it.type == EventType.ADHAN && it.at <= now && it.at > lastHandled }
            .filter { now - it.at <= Delivery.NOTICE_WINDOW }
            .maxByOrNull { it.at }
    }

    /** The silent period that [now] falls in, so that a restart in the middle of one is put right. */
    fun silenceAt(now: Long): Event? {
        val today = CivilDate.at(now, zone)
        return (-1..0).flatMap { eventsOf(today.plusDays(it)) }
            .lastOrNull { it.type == EventType.SILENCE_ON && now in it.at until it.until }
    }

    private fun eventsOf(date: CivilDate): List<Event> = buildList {
        val times = times(date)
        fun add(type: EventType, at: Long, slot: Int = 0, until: Long = 0) = add(Event(type, at, date, slot, until))

        for (prayer in Prayer.entries) {
            val i = prayer.ordinal
            if (!alerts.bells[i]) continue
            add(EventType.ADHAN, times[prayer], i)
            if (alerts.leads[i] > 0) add(EventType.LEAD, times[prayer] - alerts.leads[i] * MINUTE_MS, i)
        }

        if (alerts.morning) add(EventType.MORNING, times[Prayer.FAJR] + alerts.morningAfterFajr * MINUTE_MS)
        if (alerts.evening) add(EventType.EVENING, times[Prayer.ASR] + alerts.eveningAfterAsr * MINUTE_MS)

        if (alerts.suhoor && Hijri.from(date, hijriShift).month == Hijri.RAMADAN) {
            add(EventType.SUHOOR, times[Prayer.FAJR] - alerts.suhoorBefore * MINUTE_MS)
        }

        if (alerts.hourly) {
            for (hour in 0..23) {
                val at = date.atMinuteOfDay(hour * 60, zone)
                if (isQuiet(at, times)) continue
                add(EventType.HOURLY, at, hour)
            }
        }

        if (alerts.kahf && date.isFriday) add(EventType.KAHF, date.atMinuteOfDay(alerts.kahfMinute, zone))

        if (alerts.salawat && (date.isFriday || date.plusDays(1).isFriday)) {
            // Friday starts at sunset on Thursday and ends at sunset.
            for (hour in 1..23 step 2) {
                val at = date.atMinuteOfDay(hour * 60 + 30, zone)
                val inside = if (date.isFriday) at < times[Prayer.MAGHRIB] else at > times[Prayer.MAGHRIB]
                if (inside && !isQuiet(at, times)) add(EventType.SALAWAT, at, hour)
            }
        }

        if (alerts.silence) {
            for (prayer in Prayer.prayers) {
                val friday = date.isFriday && prayer == Prayer.DHUHR
                val from = times[prayer] + alerts.silenceAfter * MINUTE_MS
                val minutes = if (friday) maxOf(AlertSettings.FRIDAY_SILENCE, alerts.silenceFor) else alerts.silenceFor
                val until = from + minutes * MINUTE_MS
                add(EventType.SILENCE_ON, from, prayer.ordinal, until)
                add(EventType.SILENCE_OFF, until, prayer.ordinal, until)
            }
        }

        add(EventType.NEW_DAY, date.atMinuteOfDay(0, zone))
    }

    /** Reminders keep quiet at night, and around each prayer. */
    private fun isQuiet(at: Long, times: DayTimes): Boolean {
        if (at < times[Prayer.SUNRISE] || at > times[Prayer.ISHA] + 90 * MINUTE_MS) return true
        return Prayer.prayers.any { at >= times[it] - 10 * MINUTE_MS && at <= times[it] + 30 * MINUTE_MS }
    }
}

/** What to do with an event, given how late the phone delivered it. */
enum class Delivery {
    /** On time: sound and screen. */
    FULL,

    /** Late, but still useful: a quiet notification. */
    NOTICE,

    /** Too late to mean anything. */
    DROP,
    ;

    companion object {
        const val FULL_WINDOW = 5 * MINUTE_MS
        const val NOTICE_WINDOW = 30 * MINUTE_MS

        fun of(event: Event, now: Long): Delivery {
            val late = now - event.at
            return when (event.type) {
                EventType.ADHAN -> when {
                    late <= FULL_WINDOW -> FULL
                    late <= NOTICE_WINDOW -> NOTICE
                    else -> DROP
                }
                EventType.SUHOOR -> if (late <= 20 * MINUTE_MS) FULL else DROP
                EventType.LEAD -> if (late <= 4 * MINUTE_MS) FULL else DROP
                EventType.MORNING, EventType.EVENING, EventType.KAHF ->
                    if (late <= 90 * MINUTE_MS) FULL else DROP
                EventType.HOURLY, EventType.SALAWAT -> if (late <= 10 * MINUTE_MS) FULL else DROP
                EventType.SILENCE_ON -> if (now < event.until) FULL else DROP
                EventType.SILENCE_OFF, EventType.NEW_DAY -> FULL
            }
        }
    }
}
