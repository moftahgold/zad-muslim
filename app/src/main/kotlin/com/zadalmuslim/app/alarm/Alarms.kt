package com.zadalmuslim.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.edit
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.data.Phone
import com.zadalmuslim.app.data.deviceProtected
import com.zadalmuslim.app.widget.PrayerWidget
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType

/**
 * Hands the coming events to the system's alarm clock.
 *
 * Every event of the next day and a half is armed at once, not only the next one, so a single lost
 * alarm costs one reminder and never the ones after it. Arming again replaces what is there, so it
 * is safe to do at any time: after each alarm, a restart, an update, a clock change, and whenever
 * the app is opened.
 */
object Alarms {
    private const val HOURS_AHEAD = 36
    const val ACTION_EVENT = "com.zadalmuslim.app.EVENT"
    const val ACTION_SNOOZE = "com.zadalmuslim.app.SNOOZE"

    fun canBeExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager(context).canScheduleExactAlarms()

    fun armAll(context: Context, now: Long = System.currentTimeMillis()) {
        val events = context.zad.settings.current.planner.plan(now, HOURS_AHEAD)
        val prefs = prefs(context)
        val wanted = events.map { it.id }.toSet()
        prefs.getStringSet("armed", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }
            .filter { it !in wanted }
            .forEach { manager(context).cancel(pending(context, it, Intent(ACTION_EVENT))) }
        for (event in events) set(context, event.at, pending(context, event.id, event.intent()), event.type.isUrgent)
        prefs.edit { putStringSet("armed", wanted.map { it.toString() }.toSet()) }
        PrayerWidget.updateAll(context)
        WatchdogJob.schedule(context)
    }

    /** Rings the same adhan once more. Kept apart from the plan, so that arming again does not remove it. */
    fun snooze(context: Context, event: Event, at: Long) {
        val intent = event.copy(at = at).intent().setAction(ACTION_SNOOZE)
        set(context, at, pending(context, SNOOZE_ID, intent), urgent = true)
    }

    /** A real adhan in [delay] milliseconds, so that the user can see and hear that it comes on their phone. */
    fun tryOut(context: Context, delay: Long) {
        val settings = context.zad.settings.current
        val now = System.currentTimeMillis()
        val (prayer, at) = settings.planner.next(now)
        val event = Event(EventType.ADHAN, now + delay, CivilDate.at(at, settings.home.zone), prayer.ordinal)
        set(context, event.at, pending(context, TRY_ID, event.intent().setAction(ACTION_SNOOZE)), urgent = true)
    }

    private fun set(context: Context, at: Long, action: PendingIntent, urgent: Boolean) {
        val manager = manager(context)
        try {
            when {
                // Without the permission the system may move an alarm by some minutes, but it still comes.
                !canBeExact(context) -> manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, action)

                // An alarm clock wakes the phone from its deepest sleep and is never delayed.
                urgent -> manager.setAlarmClock(AlarmManager.AlarmClockInfo(at, openApp(context)), action)

                else -> manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, action)
            }
        } catch (_: SecurityException) {
            // The permission was taken away between the check and the call.
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, action)
        }
    }

    private val EventType.isUrgent: Boolean get() = 
        this == EventType.ADHAN || this == EventType.LEAD || this == EventType.SUHOOR

    private fun Event.intent(): Intent = Intent(ACTION_EVENT)
        .putExtra("type", type.name)
        .putExtra("at", at)
        .putExtra("day", date.epochDay)
        .putExtra("slot", slot)
        .putExtra("until", until)

    fun eventOf(intent: Intent): Event? {
        val type = EventType.entries.find { it.name == intent.getStringExtra("type") } ?: return null
        val at = intent.getLongExtra("at", 0).takeIf { it > 0 } ?: return null
        return Event(
            type, at, CivilDate.ofEpochDay(intent.getLongExtra("day", 0)),
            intent.getIntExtra("slot", 0), intent.getLongExtra("until", 0),
        )
    }

    fun extrasOf(event: Event) = requireNotNull(event.intent().extras)

    private fun pending(context: Context, id: Int, intent: Intent): PendingIntent = PendingIntent.getBroadcast(
        context, id,
        // The address makes each alarm its own, so that one never overwrites another.
        intent.setClass(context, AlarmReceiver::class.java).setData(Uri.parse("zad:event/$id"))
            .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
    )

    /** The adhan handled last, so that one missed while the phone was off is told once. */
    fun lastAdhan(context: Context): Long = prefs(context).getLong("lastAdhan", 0)

    fun rememberAdhan(context: Context, at: Long) = prefs(context).edit { putLong("lastAdhan", at) }

    /**
     * Whether the phone has taken back something it had granted. Some makers do so by themselves when an app
     * was not opened for a while. It is told once, and again only after the user has granted it anew.
     */
    fun heldAgain(context: Context): Boolean {
        val free = Phone.isFreeOfBatteryLimits(context) && canBeExact(context)
        val before = prefs(context).getBoolean("free", false)
        if (free != before) prefs(context).edit { putBoolean("free", free) }
        return before && !free
    }

    private fun prefs(context: Context) =
        context.deviceProtected().getSharedPreferences("alarms", Context.MODE_PRIVATE)

    private fun manager(context: Context) = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private const val SNOOZE_ID = 1_000_000
    private const val TRY_ID = 1_000_001
}
