package com.zadalmuslim.app.alarm

import android.content.Context
import android.media.AudioManager
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Delivery
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Prayer
import java.util.TimeZone

/** What happens at each event, given how late the phone delivered it. */
object Events {

    fun handle(context: Context, event: Event, now: Long) {
        val delivery = Delivery.of(event, now)
        when (event.type) {
            EventType.ADHAN -> adhan(context, event, delivery)
            EventType.LEAD -> if (delivery == Delivery.FULL) Notices.lead(context, event, now)
            EventType.MORNING, EventType.EVENING, EventType.HOURLY, EventType.SALAWAT ->
                if (delivery == Delivery.FULL) Reminder.show(context, event)
            EventType.KAHF -> if (delivery == Delivery.FULL) Notices.kahf(context)
            EventType.SILENCE_ON -> if (delivery == Delivery.FULL) Silence.begin(context, event.until)
            EventType.SILENCE_OFF -> Silence.end(context)
            EventType.SUHOOR -> if (delivery == Delivery.FULL) Notices.suhoor(context)
            EventType.NEW_DAY -> Unit
        }
    }

    private fun adhan(context: Context, event: Event, delivery: Delivery) {
        Notices.cancelLead(context)
        if (delivery != Delivery.DROP) Alarms.rememberAdhan(context, event.at)
        when {
            delivery == Delivery.DROP -> Unit
            delivery == Delivery.NOTICE -> Notices.missed(context, event)
            event.prayer == Prayer.SUNRISE -> Notices.sunrise(context, event)
            inCall(context) -> Notices.adhanWithoutSound(context, event)
            !AdhanService.play(context, event) -> Notices.adhanFromSystem(context, event)
        }
    }

    /** After the phone starts or its clock moves: tell of an adhan that has just passed, and put silence right. */
    fun catchUp(context: Context, now: Long, started: Boolean) {
        val planner = context.zad.settings.current.planner
        if (started) {
            AdhanService.restoreVolume(context)
            planner.missedAdhan(now, Alarms.lastAdhan(context))?.let {
                Alarms.rememberAdhan(context, it.at)
                Notices.missed(context, it)
            }
        }
        val silence = if (context.zad.settings.current.alerts.silence) planner.silenceAt(now) else null
        if (silence != null) Silence.begin(context, silence.until) else Silence.end(context)
    }

    /** The phone landed in another time zone. Its location cannot be read from here, so ask to open the app. */
    fun zoneChanged(context: Context) {
        val settings = context.zad.settings.current
        val now = System.currentTimeMillis()
        val moved = TimeZone.getDefault().getOffset(now) != settings.home.zone.getOffset(now)
        if (settings.introDone && settings.followLocation && moved) {
            Notices.travelled(context, Cities.guessHome(context).city)
        }
    }

    private fun inCall(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION ||
            audio.mode == AudioManager.MODE_RINGTONE
    }

    const val SNOOZE_MS = 10 * MINUTE_MS
}
