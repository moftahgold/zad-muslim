package com.zadalmuslim.app

import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Looper
import android.view.WindowManager
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.alarm.AdhanActivity
import com.zadalmuslim.app.alarm.AdhanService
import com.zadalmuslim.app.alarm.AlarmReceiver
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.alarm.Events
import com.zadalmuslim.app.alarm.Reminder
import com.zadalmuslim.app.alarm.SystemReceiver
import com.zadalmuslim.app.data.Home
import com.zadalmuslim.app.data.SettingsStore
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.Prayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowSettings

/**
 * The adhan and the reminders on old and new versions of Android, in the states a phone can be in:
 * restarted, silent, in Do Not Disturb, in a call, without permissions, and with a changed clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 26, 28, 29, 31, 33, 34, 36])
open class PhoneStatesTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val alarms get() = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val audio get() = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val notices get() = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val benghazi = Home("بنغازي", "LY", Place(32.12, 20.07), "Africa/Tripoli")

    @Before
    fun prepare() {
        if (Build.VERSION.SDK_INT >= 31) ShadowAlarmManager.setCanScheduleExactAlarms(true)
        if (Build.VERSION.SDK_INT >= 33) shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(50_000, 0) }
        app.zad.settings.update { it.copy(home = benghazi, introDone = true) }
    }

    @After
    fun tidy() {
        Reminder.close()
        // Many tests only ask for the adhan. Without this it would count as playing in the next one.
        Robolectric.buildService(AdhanService::class.java).create().destroy()
    }

    private fun armed(): List<Event> = shadowOf(alarms).scheduledAlarms.mapNotNull { alarm ->
        shadowOf(alarm.operation).savedIntent?.let(Alarms::eventOf)
    }

    private fun event(type: EventType, slot: Int? = null): Event {
        val now = System.currentTimeMillis()
        return app.zad.settings.current.planner.plan(now, 24 * 8).first { it.type == type && (it.prayer == null || slot == null || it.slot == slot) }
    }

    /** As the system does it: the stored intent, given to the receiver. */
    private fun ring(event: Event, context: Context = app) =
        AlarmReceiver().onReceive(context, Intent(Alarms.ACTION_EVENT).putExtras(Alarms.extrasOf(event)))

    private fun titles(): List<String> = shadowOf(notices).allNotifications.map { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() }

    private fun startedAdhan(): Intent? = generateSequence { shadowOf(app).nextStartedService }
        .firstOrNull { it.component == ComponentName(app, AdhanService::class.java) }

    @Test
    fun `arms every adhan and warning of the next day`() {
        Alarms.armAll(app)
        val armed = armed()
        val now = System.currentTimeMillis()
        val planned = app.zad.settings.current.planner.plan(now, 24)
        for (event in planned) assertTrue("$event", armed.any { it.type == event.type && it.at == event.at })
        assertTrue(armed.count { it.type == EventType.ADHAN } >= 5)
        for (prayer in Prayer.prayers) {
            val adhan = armed.first { it.type == EventType.ADHAN && it.prayer == prayer }
            assertTrue(armed.any { it.type == EventType.LEAD && it.at == adhan.at - 10 * MINUTE_MS } || adhan.at - now < 10 * MINUTE_MS)
        }
        // Shown by the system as the next alarm, and never held back by a sleeping phone.
        assertNotNull(alarms.nextAlarmClock)
        // Arming again does not add a second one.
        Alarms.armAll(app)
        assertEquals(armed.size, armed().size)
    }

    @Test
    fun `the warning moves to five minutes`() {
        app.zad.settings.update { s -> s.copy(alerts = s.alerts.copy(leads = s.alerts.leads.map { if (it > 0) 5 else 0 })) }
        Alarms.armAll(app)
        val armed = armed()
        val lead = armed.filter { it.type == EventType.LEAD }.maxBy { it.at }
        assertTrue(armed.any { it.type == EventType.ADHAN && it.at == lead.at + 5 * MINUTE_MS } || lead.at + 5 * MINUTE_MS > armed.maxOf { it.at })
        assertEquals(armed.size, armed.distinctBy { it.id }.size)
    }

    @Test
    fun `still arms without the permission for exact alarms`() {
        if (Build.VERSION.SDK_INT < 31) return
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        Alarms.armAll(app)
        assertTrue(armed().count { it.type == EventType.ADHAN } >= 5)
        assertNull(alarms.nextAlarmClock)
    }

    @Test
    fun `everything is put back after a restart, an update and a clock change`() {
        val actions = listOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
        for (action in actions) {
            // The system calls it: it is in the manifest.
            val known = app.packageManager.queryBroadcastReceivers(Intent(action).setPackage(app.packageName), 0)
            assertTrue(action, known.any { it.activityInfo.name == SystemReceiver::class.java.name })
            for (alarm in shadowOf(alarms).scheduledAlarms.toList()) alarm.operation?.let(alarms::cancel)
            assertEquals(0, armed().size)
            SystemReceiver().onReceive(app, Intent(action))
            assertTrue(action, armed().count { it.type == EventType.ADHAN } >= 5)
        }
    }

    @Test
    fun `other apps cannot use the receiver`() {
        SystemReceiver().onReceive(app, Intent("something.else"))
        assertEquals(0, armed().size)
    }

    @Test
    fun `works before the first unlock after a restart`() {
        if (Build.VERSION.SDK_INT < 24) return
        shadowOf(app.getSystemService(Context.USER_SERVICE) as android.os.UserManager).setUserUnlocked(false)
        // What was chosen before the restart is read again.
        assertEquals("بنغازي", SettingsStore(app).current.home.city)
        SystemReceiver().onReceive(app, Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED))
        assertTrue(armed().any { it.type == EventType.ADHAN })
        ring(event(EventType.ADHAN, Prayer.ASR.ordinal))
        assertNotNull(startedAdhan())
        // Reading progress is still locked, so this must be a plain notification.
        ring(event(EventType.MORNING))
        assertTrue("أذكار الصباح" in titles())
    }

    @Test
    fun `the adhan plays in silent mode and gives the volume back`() {
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        val top = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 1, 0)
        app.zad.settings.update { it.copy(volume = 100, fadeIn = false) }

        ring(event(EventType.ADHAN, Prayer.MAGHRIB.ordinal))
        val command = requireNotNull(startedAdhan())
        val service = Robolectric.buildService(AdhanService::class.java, command).create().startCommand(0, 1)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(top, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        assertTrue(requireNotNull(AdhanService.flow.value).playing)
        val shown = shadowOf(service.get() as Service).lastForegroundNotification
        assertNotNull(shown)
        assertNotNull("opens over the lock", shown.fullScreenIntent)
        assertEquals(2, shown.actions.size)
        assertTrue(shown.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("المغرب"))

        service.withIntent(Intent(app, AdhanService::class.java).setAction(AdhanService.STOP)).startCommand(0, 2)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(requireNotNull(AdhanService.flow.value).playing)
        assertEquals(1, audio.getStreamVolume(AudioManager.STREAM_ALARM))
        service.destroy()
    }

    @Test
    fun `ten minutes later rings the same adhan again`() {
        ring(event(EventType.ADHAN, Prayer.ISHA.ordinal))
        val service = Robolectric.buildService(AdhanService::class.java, startedAdhan()).create().startCommand(0, 1)
        val before = System.currentTimeMillis()
        service.withIntent(Intent(app, AdhanService::class.java).setAction(AdhanService.SNOOZE)).startCommand(0, 2)
        val again = shadowOf(alarms).scheduledAlarms.first { shadowOf(it.operation).savedIntent.action == Alarms.ACTION_SNOOZE }
        val event = requireNotNull(Alarms.eventOf(shadowOf(again.operation).savedIntent))
        assertEquals(Prayer.ISHA, event.prayer)
        assertTrue(event.at - before in 9 * MINUTE_MS..11 * MINUTE_MS)
        // Arming everything again leaves it alone.
        Alarms.armAll(app)
        assertTrue(shadowOf(alarms).scheduledAlarms.any { shadowOf(it.operation).savedIntent.action == Alarms.ACTION_SNOOZE })
        service.destroy()
    }

    @Test
    fun `when the phone refuses to play, the system sounds the adhan`() {
        val strict = object : ContextWrapper(app) {
            override fun startForegroundService(service: Intent?): ComponentName = throw IllegalStateException("not allowed")
            override fun startService(service: Intent?): ComponentName = throw IllegalStateException("not allowed")
        }
        ring(event(EventType.ADHAN, Prayer.DHUHR.ordinal), strict)
        assertNull(startedAdhan())
        val notice = shadowOf(notices).allNotifications.single { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains("الظهر") }
        if (Build.VERSION.SDK_INT >= 26) assertNotNull(notices.getNotificationChannel(notice.channelId).sound) else assertNotNull(notice.sound)
        // And all the others are still armed.
        assertTrue(armed().count { it.type == EventType.ADHAN } >= 5)
    }

    @Test
    fun `a call is not disturbed`() {
        audio.mode = AudioManager.MODE_IN_CALL
        ring(event(EventType.ADHAN, Prayer.ASR.ordinal))
        assertNull(startedAdhan())
        assertTrue(titles().any { "العصر" in it })
    }

    @Test
    fun `an adhan that passed while the phone was off is told once`() {
        val event = event(EventType.ADHAN, Prayer.FAJR.ordinal)
        Events.catchUp(app, event.at + 10 * MINUTE_MS, started = true)
        assertEquals(1, titles().count { it.startsWith("دخل وقت الفجر") })
        assertNull(startedAdhan())
        notices.cancelAll()
        Events.catchUp(app, event.at + 11 * MINUTE_MS, started = true)
        assertEquals(0, titles().size)
    }

    @Test
    fun `the warning says what is left and leaves when the adhan comes`() {
        val lead = event(EventType.LEAD, Prayer.ASR.ordinal)
        ring(lead)
        assertTrue(titles().toString(), titles().any { "العصر" in it })
        ring(event(EventType.ADHAN, Prayer.ASR.ordinal))
        assertEquals(0, titles().size)
        assertNotNull(startedAdhan())
    }

    @Test
    fun `adhkar come as a bubble, or as a notification without the permission`() {
        ShadowSettings.setCanDrawOverlays(false)
        ring(event(EventType.EVENING))
        assertEquals(listOf("أذكار المساء"), titles())
        assertEquals(0, windows())
        notices.cancelAll()

        ShadowSettings.setCanDrawOverlays(true)
        ring(event(EventType.MORNING))
        assertEquals(emptyList<String>(), titles())
        assertEquals("the button and its label", 2, windows())
        Reminder.close()
        assertEquals(0, windows())

        // On a locked phone it is on the lock screen too.
        shadowOf(app.getSystemService(Context.KEYGUARD_SERVICE) as android.app.KeyguardManager).setKeyguardLocked(true)
        ring(event(EventType.MORNING))
        assertEquals(listOf("أذكار الصباح"), titles())
    }

    private fun windows(): Int {
        val manager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowWindowManagerImpl>(manager).views.size
    }

    @Test
    fun `quiet in prayer never touches what the user set`() {
        app.zad.settings.update { it.copy(alerts = it.alerts.copy(silence = true)) }
        val on = event(EventType.SILENCE_ON)
        val off = event(EventType.SILENCE_OFF)
        // Without the permission nothing happens.
        ring(on)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, notices.currentInterruptionFilter)
        shadowOf(notices).setNotificationPolicyAccessGranted(true)
        ring(on)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALARMS, notices.currentInterruptionFilter)
        ring(off)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_ALL, notices.currentInterruptionFilter)
        // The user's own Do Not Disturb stays on afterwards, and the adhan still comes.
        notices.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        ring(on)
        ring(event(EventType.ADHAN, Prayer.ISHA.ordinal))
        assertNotNull(startedAdhan())
        ring(off)
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, notices.currentInterruptionFilter)
    }

    @Test
    fun `the screens open`() {
        val adhan = event(EventType.ADHAN, Prayer.MAGHRIB.ordinal)
        Robolectric.buildActivity(AdhanActivity::class.java, AdhanActivity.intent(app, adhan)).setup().use {
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(it.get().isFinishing)
        }
        Robolectric.buildActivity(MainActivity::class.java).setup().use {
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(it.get().isFinishing)
        }
        assertTrue("opening the app arms the alarms", armed().any { it.type == EventType.ADHAN })
    }

    @Test
    fun `no bubble stays over the adhan`() {
        ShadowSettings.setCanDrawOverlays(true)
        ring(event(EventType.EVENING))
        assertEquals(2, windows())
        ring(event(EventType.ADHAN, Prayer.MAGHRIB.ordinal))
        val service = Robolectric.buildService(AdhanService::class.java, startedAdhan()).create().startCommand(0, 1)
        assertEquals(0, windows())
        assertTrue("still waiting", "أذكار المساء" in titles())
        ring(event(EventType.EVENING))
        assertEquals(0, windows())
        service.destroy()
        ring(event(EventType.EVENING))
        assertEquals(2, windows())
    }

    @Test
    fun `an adhan that nobody stopped lets the phone sleep, and its screen is gone before the next one`() {
        fun lit(activity: AdhanActivity) = activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0
        // The clock of the test runs ahead while the screen is drawn.
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(400_000, 0) }
        ring(event(EventType.ADHAN, Prayer.ISHA.ordinal))
        val start = requireNotNull(startedAdhan())
        val adhan = requireNotNull(Alarms.eventOf(start))
        val service = Robolectric.buildService(AdhanService::class.java, start).create().startCommand(0, 1)
        val screen = Robolectric.buildActivity(AdhanActivity::class.java, AdhanActivity.intent(app, adhan)).setup()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(lit(screen.get()))
        // The power button in the middle of it: the screen is still there to stop the adhan.
        screen.pause().stop()
        assertFalse(screen.get().isFinishing)
        screen.restart().start().resume()
        service.withIntent(Intent(app, AdhanService::class.java).setAction(AdhanService.STOP)).startCommand(0, 2)
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(lit(screen.get()))
        assertFalse(screen.get().isFinishing)
        screen.pause().stop()
        assertTrue(screen.get().isFinishing)
        service.destroy()
    }

    @Test
    fun `no permission is asked for that the store refuses`() {
        val info = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS)
        val refused = listOf("USE_EXACT_ALARM", "ACCESS_BACKGROUND_LOCATION", "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "READ_PHONE_STATE", "QUERY_ALL_PACKAGES")
        assertEquals(emptyList<String>(), info.requestedPermissions.orEmpty().filter { p -> refused.any { p.endsWith(it) } })
    }

}

/** The oldest version the app runs on. New Robolectric versions left it out, so it needs one of its own: see build.gradle.kts. */
@Config(sdk = [23])
class Android6Test : PhoneStatesTest()
