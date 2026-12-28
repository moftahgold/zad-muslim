package com.zadalmuslim.core

import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerTest {
    private val zone = TimeZone.getTimeZone("Africa/Tripoli")
    private val benghazi = Place(32.1167, 20.0667)
    private val calculation = CalculationSettings(Method.EGYPT)
    private val all = AlertSettings(hourly = true, silence = true)

    private fun planner(alerts: AlertSettings = AlertSettings()) = Planner(benghazi, zone, calculation, alerts)
    private fun at(date: CivilDate, clock: String): Long {
        val (h, m) = clock.split(':').map(String::toInt)
        return date.atMinuteOfDay(h * 60 + m, zone)
    }
    private fun clock(millis: Long) = minuteOfDay(millis, zone).let { "%d:%02d".format(it / 60, it % 60) }

    private val monday = CivilDate(2026, 12, 28)

    @Test
    fun `a day has a warning ten minutes before every adhan`() {
        val plan = planner().plan(at(monday, "0:01"), 24)
        val adhans = plan.filter { it.type == EventType.ADHAN }
        assertEquals(listOf("6:05", "12:42", "15:25", "17:43", "19:08"), adhans.map { clock(it.at) })
        val leads = plan.filter { it.type == EventType.LEAD }
        assertEquals(listOf("5:55", "12:32", "15:15", "17:33", "18:58"), leads.map { clock(it.at) })
        assertEquals(listOf("6:35"), plan.filter { it.type == EventType.MORNING }.map { clock(it.at) })
        assertEquals(listOf("16:40"), plan.filter { it.type == EventType.EVENING }.map { clock(it.at) })
    }

    @Test
    fun `the warning can be five minutes, or off`() {
        val plan = planner(AlertSettings(leads = listOf(5, 0, 0, 5, 5, 5))).plan(at(monday, "0:01"), 24)
        assertEquals(listOf("6:00", "15:20", "17:38", "19:03"), plan.filter { it.type == EventType.LEAD }.map { clock(it.at) })
    }

    @Test
    fun `ids never clash inside a plan, and stay the same when planned again`() {
        for (day in 0..400) {
            val now = at(monday.plusDays(day), "13:00")
            val plan = planner(all).plan(now)
            assertEquals(plan.size, plan.map { it.id }.toSet().size)
            val later = planner(all).plan(now + 60 * MINUTE_MS).associateBy { it.id }
            for (event in plan) later[event.id]?.let { assertEquals(event, it) }
            assertTrue("${plan.size} alarms", plan.size < 120)
        }
    }

    @Test
    fun `every adhan of a year is planned exactly once`() {
        var now = at(monday, "0:00")
        val end = at(monday.plusDays(365), "0:00")
        val seen = mutableListOf<Event>()
        while (now < end) {
            val next = planner().plan(now).first { it.type == EventType.ADHAN }
            seen += next
            now = next.at
        }
        val whole = seen.filter { it.at < end }
        assertEquals(365 * 5, whole.size)
        assertEquals(whole.size, whole.map { it.at }.toSet().size)
    }

    @Test
    fun `next and current prayer across midnight`() {
        val planner = planner()
        assertEquals(Prayer.FAJR, planner.next(at(monday, "23:30")).first)
        assertEquals(planner.times(monday.plusDays(1))[Prayer.FAJR], planner.next(at(monday, "23:30")).second)
        assertEquals(Prayer.FAJR, planner.next(at(monday, "1:00")).first)
        assertEquals(Prayer.ISHA, planner.current(at(monday, "1:00")).first)
        assertEquals(Prayer.DHUHR, planner.next(at(monday, "7:00")).first)
        assertEquals(Prayer.MAGHRIB, planner.next(at(monday, "17:42")).first)
        assertEquals(Prayer.ISHA, planner.next(at(monday, "17:43")).first)
    }

    @Test
    fun `friday has the cave, blessings and a longer silence`() {
        val friday = CivilDate(2027, 1, 1)
        assertTrue(friday.isFriday)
        val plan = planner(all).plan(at(friday.plusDays(-1), "12:00"), 48)
        assertEquals(listOf("9:00"), plan.filter { it.type == EventType.KAHF }.map { clock(it.at) })
        val blessings = plan.filter { it.type == EventType.SALAWAT }
        assertTrue(blessings.isNotEmpty())
        val sunsetBefore = planner().times(friday.plusDays(-1))[Prayer.MAGHRIB]
        val sunset = planner().times(friday)[Prayer.MAGHRIB]
        assertTrue(blessings.all { it.at in sunsetBefore..sunset })
        val noon = plan.first { it.type == EventType.SILENCE_ON && it.date == friday && it.prayer == Prayer.DHUHR }
        assertEquals(60 * MINUTE_MS, noon.until - noon.at)
        val asr = plan.first { it.type == EventType.SILENCE_ON && it.date == friday && it.prayer == Prayer.ASR }
        assertEquals(20 * MINUTE_MS, asr.until - asr.at)
        assertTrue(planner(all).plan(at(monday, "0:00"), 24).none { it.type == EventType.KAHF || it.type == EventType.SALAWAT })
    }

    @Test
    fun `every silence is ended`() {
        val plan = planner(all).plan(at(monday, "0:00"), 48)
        for (on in plan.filter { it.type == EventType.SILENCE_ON }) {
            assertNotNull(plan.firstOrNull { it.type == EventType.SILENCE_OFF && it.at == on.until && it.slot == on.slot } ?: on.takeIf { it.until > at(monday.plusDays(2), "0:00") })
        }
    }

    @Test
    fun `a phone switched on during or after a prayer is put right`() {
        val planner = planner(all)
        assertNotNull(planner.silenceAt(at(monday, "15:40")))
        assertNull(planner.silenceAt(at(monday, "15:55")))
        assertEquals(Prayer.ASR, planner.missedAdhan(at(monday, "15:45"), 0)?.prayer)
        assertNull("told once", planner.missedAdhan(at(monday, "15:45"), at(monday, "15:25")))
        assertNull("too late", planner.missedAdhan(at(monday, "16:30"), 0))
    }

    @Test
    fun `late events are softened or dropped`() {
        val adhan = planner().plan(at(monday, "15:00")).first { it.type == EventType.ADHAN }
        assertEquals(Delivery.FULL, Delivery.of(adhan, adhan.at + 2_000))
        assertEquals(Delivery.NOTICE, Delivery.of(adhan, adhan.at + 12 * MINUTE_MS))
        assertEquals(Delivery.DROP, Delivery.of(adhan, adhan.at + 45 * MINUTE_MS))
        val lead = planner().plan(at(monday, "15:00")).first { it.type == EventType.LEAD }
        assertEquals(Delivery.DROP, Delivery.of(lead, lead.at + 6 * MINUTE_MS))
    }

    @Test
    fun `suhoor rings an hour before fajr, in ramadan only`() {
        val on = AlertSettings(suhoor = true)
        assertEquals(0, planner(on).plan(at(monday, "0:01"), 48).count { it.type == EventType.SUHOOR })
        val inRamadan = CivilDate(2027, 2, 15)
        val plan = planner(on).plan(at(inRamadan, "0:01"), 24)
        val fajr = plan.first { it.type == EventType.ADHAN && it.prayer == Prayer.FAJR }
        assertEquals(listOf(fajr.at - 60 * MINUTE_MS), plan.filter { it.type == EventType.SUHOOR }.map { it.at })
        assertEquals(0, planner().plan(at(inRamadan, "0:01"), 24).count { it.type == EventType.SUHOOR })
    }

    @Test
    fun `hourly reminders keep away from prayers and from the night`() {
        val hours = planner(all).plan(at(monday, "0:00"), 24).filter { it.type == EventType.HOURLY }.map { clock(it.at) }
        assertEquals(listOf("8:00", "9:00", "10:00", "11:00", "12:00", "14:00", "15:00", "16:00", "17:00", "20:00"), hours)
    }
}
