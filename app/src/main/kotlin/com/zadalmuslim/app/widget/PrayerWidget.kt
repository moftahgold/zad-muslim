package com.zadalmuslim.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Verses
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Prayer
import com.zadalmuslim.core.minuteOfDay

/**
 * The next prayer, the time left until it, the times of the day and the verse of the day, on the home screen.
 * It is drawn anew with every alarm.
 */
class PrayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        for (id in ids) manager.updateAppWidget(id, views(context, manager.getAppWidgetOptions(id)))
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        manager.updateAppWidget(id, views(context, options))

    companion object {
        fun updateAll(context: Context) {
            // Some phones, such as those for children, come without widgets.
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, PrayerWidget::class.java)) ?: return
            for (id in ids) manager.updateAppWidget(id, views(context, manager.getAppWidgetOptions(id)))
        }

        fun views(context: Context, options: Bundle, now: Long = System.currentTimeMillis()): RemoteViews {
            val settings = context.zad.settings.current
            val planner = settings.planner
            val zone = settings.home.zone
            val (next, at) = planner.next(now)
            val views = RemoteViews(context.packageName, R.layout.widget_prayer)
            views.setTextViewText(R.id.name, next.arabic)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                views.setChronometer(R.id.left, SystemClock.elapsedRealtime() + at - now, null, true)
                views.setChronometerCountDown(R.id.left, true)
            } else {
                // Android 6 can only count up, so the time of the adhan is shown instead.
                views.setViewVisibility(R.id.left, View.GONE)
                views.setViewVisibility(R.id.at, View.VISIBLE)
                views.setTextViewText(R.id.at, Words.clock(at, zone, settings.clock24))
                views.setTextViewText(R.id.label, context.getString(R.string.widget_name))
            }

            // The strip shows the day of the next prayer: after Isha that is tomorrow.
            val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110)
            views.setViewVisibility(R.id.label, if (height >= 135) View.VISIBLE else View.GONE)
            views.setViewVisibility(R.id.times, if (height >= 90) View.VISIBLE else View.GONE)
            views.removeAllViews(R.id.times)
            val times = planner.times(CivilDate.at(at, zone))
            for (prayer in Prayer.prayers) {
                val cell = RemoteViews(context.packageName, R.layout.widget_time)
                cell.setTextViewText(R.id.cell_name, prayer.arabic)
                cell.setTextViewText(R.id.cell_time, Words.bareClock(minuteOfDay(times[prayer], zone), settings.clock24))
                if (prayer == next) {
                    cell.setInt(R.id.cell, "setBackgroundResource", R.drawable.widget_chosen)
                    val petrol = context.getColor(R.color.emerald)
                    cell.setTextColor(R.id.cell_name, petrol)
                    cell.setTextColor(R.id.cell_time, petrol)
                }
                views.addView(R.id.times, cell)
            }
            // The verse of the day, the first of the three that the home screen of the app shows today.
            val verse = Verses.of(CivilDate.at(now, zone).epochDay).firstOrNull()
            val tall = height >= 180 && verse != null
            views.setViewVisibility(R.id.verse_box, if (tall) View.VISIBLE else View.GONE)
            if (tall && verse != null) {
                views.setTextViewText(R.id.verse, "﴿${verse.text}﴾")
                views.setTextViewText(R.id.verse_source, verse.source)
            }
            views.setOnClickPendingIntent(
                R.id.root,
                PendingIntent.getActivity(
                    context, 9, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            return views
        }
    }
}
