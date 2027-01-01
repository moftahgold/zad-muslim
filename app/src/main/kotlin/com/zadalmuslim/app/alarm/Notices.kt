package com.zadalmuslim.app.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType
import com.zadalmuslim.core.MINUTE_MS

object Notices {
    const val ADHAN_ID = 1
    private const val LEAD_ID = 2
    private const val ADHKAR_ID = 3
    private const val KAHF_ID = 4
    private const val PLACE_ID = 5
    private const val SUHOOR_ID = 6
    private const val HELD_ID = 7

    private const val ADHAN = "adhan"
    private const val ADHAN_SOUND = "adhan_sound"
    private const val LEAD = "lead"

    /** The warning before a prayer, spoken by [Wudu], so the notification itself only vibrates. */
    private const val LEAD_WUDU = "lead_wudu"
    private const val ADHKAR = "adhkar"
    private const val QUIET = "quiet"

    fun makeChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val alarm = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        fun channel(id: String, name: String, about: String, importance: Int, more: NotificationChannel.() -> Unit = {}) =
            NotificationChannel(id, name, importance).apply {
                description = about
                more()
            }

        manager(context).createNotificationChannels(
            listOf(
                channel(ADHAN, "الأذان", "شاشة الأذان وأزرار التحكم بصوته", NotificationManager.IMPORTANCE_HIGH) {
                    // The sound is played by the app itself, so that it can be stopped and turned down.
                    setSound(null, null)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                },
                channel(ADHAN_SOUND, "الأذان بصوت النظام", "حين يمنع الهاتف التطبيق من تشغيل الأذان", NotificationManager.IMPORTANCE_HIGH) {
                    setSound(toneUri(context), alarm)
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                    setBypassDnd(true)
                },
                channel(LEAD, "الشروق والتطبيق", "حين تشرق الشمس، وحين يحتاج التطبيق انتباهك", NotificationManager.IMPORTANCE_HIGH) {
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                channel(LEAD_WUDU, "تنبيه الوضوء قبل الصلاة", "صوت يذكّر بالوضوء قبل كل أذان بالمدة التي تختارها", NotificationManager.IMPORTANCE_HIGH) {
                    // The reminder is spoken by the app, so the channel itself makes no sound.
                    setSound(null, null)
                    enableVibration(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                channel(ADHKAR, "الأذكار", "أذكار الصباح والمساء وتذكير الجمعة", NotificationManager.IMPORTANCE_DEFAULT) {
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
                channel(QUIET, "إشعارات بلا صوت", "أذان فات والهاتف مغلق، وتغيّر المنطقة", NotificationManager.IMPORTANCE_LOW),
            ),
        )
    }

    /** The adhan while it sounds. On a locked phone the system opens the adhan screen from it. */
    fun playing(context: Context, event: Event, soundName: String): Notification {
        val screen = AdhanActivity.intent(context, event)
        val open = PendingIntent.getActivity(context, 1, screen, UPDATE)
        return adhanBase(context, event, ADHAN)
            .setContentText(soundName)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setOngoing(true)
            .addAction(0, "أوقف الأذان", AdhanService.pending(context, AdhanService.STOP))
            .addAction(0, "ذكّرني بعد 10 دقائق", AdhanService.pending(context, AdhanService.SNOOZE))
            .setDeleteIntent(AdhanService.pending(context, AdhanService.STOP))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** Stays for a while after the adhan has ended or was stopped. */
    fun ended(context: Context, event: Event) = post(
        context, ADHAN_ID,
        adhanBase(context, event, QUIET).setTimeoutAfter(30 * MINUTE_MS).setAutoCancel(true).setSilent(true),
    )

    /** During a call: tell, but do not sound into it. */
    fun adhanWithoutSound(context: Context, event: Event) = post(
        context, ADHAN_ID,
        adhanBase(context, event, ADHAN).setAutoCancel(true).setVibrate(longArrayOf(0, 400, 200, 400)),
    )

    /** The phone did not let the app play the adhan, so the system sounds it as a notification. */
    fun adhanFromSystem(context: Context, event: Event) {
        val open = PendingIntent.getActivity(context, 1, AdhanActivity.intent(context, event), UPDATE)
        post(
            context, ADHAN_ID,
            adhanBase(context, event, ADHAN_SOUND).setAutoCancel(true)
                .setSound(toneUri(context), android.media.AudioManager.STREAM_ALARM)
                .setFullScreenIntent(open, true),
        )
    }

    fun missed(context: Context, event: Event) {
        val prayer = event.prayer ?: return
        post(
            context, ADHAN_ID,
            builder(context, QUIET)
                .setContentTitle("دخل وقت ${prayer.arabic} ${time(context, event.at)}")
                .setContentText("كان الهاتف مغلقًا وقت الأذان")
                .setWhen(event.at).setShowWhen(true)
                .setContentIntent(app(context))
                .setAutoCancel(true),
        )
    }

    /** Rings until the user answers it. */
    fun suhoor(context: Context) {
        val settings = context.zad.settings.current
        val (_, fajr) = settings.planner.next(System.currentTimeMillis())
        post(
            context, SUHOOR_ID,
            builder(context, ADHAN_SOUND)
                .setContentTitle("وقت السحور")
                .setContentText("أذان الفجر ${time(context, fajr)}")
                .setSound(toneUri(context), android.media.AudioManager.STREAM_ALARM)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setTimeoutAfter(10 * MINUTE_MS)
                .setContentIntent(app(context))
                .setAutoCancel(true),
            insistent = true,
        )
    }

    fun sunrise(context: Context, event: Event) = post(
        context, ADHAN_ID,
        builder(context, LEAD)
            .setContentTitle("أشرقت الشمس ${time(context, event.at)}")
            .setContentText(context.zad.settings.current.home.city)
            .setTimeoutAfter(20 * MINUTE_MS)
            .setContentIntent(app(context))
            .setAutoCancel(true),
    )

    /** The warning before a prayer. It goes away by itself when the adhan comes. */
    fun lead(context: Context, event: Event, now: Long) {
        val prayer = event.prayer ?: return
        val settings = context.zad.settings.current
        val at = settings.planner.times(event.date)[prayer]
        if (at <= now) return
        post(
            context, LEAD_ID,
            builder(context, LEAD_WUDU)
                .setContentTitle(Words.leadTitle(prayer, at - now))
                .setContentText("تنبيه للوضوء: ${prayer.arabic} ${time(context, at)}، ${settings.home.city}")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setDefaults(NotificationCompat.DEFAULT_VIBRATE or NotificationCompat.DEFAULT_LIGHTS)
                .setSound(null)
                .setWhen(at).setUsesChronometer(true).setChronometerCountDown(true)
                .setTimeoutAfter(at - now)
                .setContentIntent(app(context))
                .setAutoCancel(true),
        )
        if (allowed(context)) Wudu.speak(context, prayer, ((at - now + 30_000) / 60_000).toInt().coerceAtLeast(1))
    }

    fun cancelLead(context: Context) = manager(context).cancel(LEAD_ID)

    fun adhkar(context: Context, type: EventType) {
        val morning = type == EventType.MORNING
        post(
            context, ADHKAR_ID,
            builder(context, ADHKAR)
                .setContentTitle(if (morning) "أذكار الصباح" else "أذكار المساء")
                .setContentText("حان وقتها، اضغط لتقرأها")
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(app(context, if (morning) MainActivity.OPEN_MORNING else MainActivity.OPEN_EVENING))
                .setTimeoutAfter(180 * MINUTE_MS)
                .setAutoCancel(true),
        )
    }

    fun dhikr(context: Context, text: String) = post(
        context, ADHKAR_ID,
        builder(context, QUIET).setContentTitle(text).setContentIntent(app(context)).setTimeoutAfter(30 * MINUTE_MS).setAutoCancel(true),
    )

    fun cancelAdhkar(context: Context) = manager(context).cancel(ADHKAR_ID)

    fun kahf(context: Context) = post(
        context, KAHF_ID,
        builder(context, ADHKAR)
            .setContentTitle("سورة الكهف")
            .setContentText("اليوم الجمعة، اضغط لتقرأها")
            .setContentIntent(app(context, MainActivity.OPEN_KAHF))
            .setAutoCancel(true),
    )

    fun travelled(context: Context, guess: String) = post(
        context, PLACE_ID,
        builder(context, ADHKAR)
            .setContentTitle("تغيّرت منطقتك الزمنية")
            .setContentText("افتح التطبيق لتصبح المواقيت حسب مكانك الجديد، مثل $guess")
            .setContentIntent(app(context))
            .setAutoCancel(true),
    )

    /** The phone has limited the app again by itself. See [Alarms.heldAgain]. */
    fun held(context: Context) = post(
        context, HELD_ID,
        builder(context, LEAD)
            .setContentTitle("أعاد هاتفك تقييد التطبيق")
            .setContentText("قد يتأخر الأذان. اضغط هنا لترفع القيد.")
            .setContentIntent(app(context, MainActivity.OPEN_PHONE))
            .setAutoCancel(true),
    )

    private fun adhanBase(context: Context, event: Event, channel: String): NotificationCompat.Builder {
        val prayer = requireNotNull(event.prayer)
        // Not event.at, which is later when the adhan was put off.
        val at = context.zad.settings.current.planner.times(event.date)[prayer]
        return builder(context, channel)
            .setContentTitle("حان الآن موعد أذان ${prayer.arabic} ${time(context, at)}")
            .setContentText(context.zad.settings.current.home.city)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (channel == QUIET) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setContentIntent(app(context))
    }

    private fun builder(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat)
        .setColor(ContextCompat.getColor(context, R.color.petrol))
        .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, builder: NotificationCompat.Builder, insistent: Boolean = false) {
        if (!allowed(context)) return
        val notice = builder.build()
        if (insistent) notice.flags = notice.flags or Notification.FLAG_INSISTENT
        NotificationManagerCompat.from(context).notify(id, notice)
    }

    fun allowed(context: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun app(context: Context, open: String? = null): PendingIntent = PendingIntent.getActivity(
        context, open.hashCode(),
        Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN, open).setAction("open:$open")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        UPDATE,
    )

    private fun time(context: Context, at: Long): String =
        context.zad.settings.current.let { Words.clock(at, it.home.zone, it.clock24) }

    private fun toneUri(context: Context): Uri =
        Uri.parse("android.resource://${context.packageName}/${R.raw.tone_calm}")

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private const val UPDATE = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
}
