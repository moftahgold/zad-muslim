package com.zadalmuslim.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.alarm.Reminder
import com.zadalmuslim.app.data.Home
import com.zadalmuslim.app.widget.PrayerWidget
import com.zadalmuslim.core.CivilDate
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType
import com.zadalmuslim.core.Place
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.io.File
import java.io.FileOutputStream

/** Pictures of what shows outside the app: the widget and the bubbles. Kept in build/screens. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [35])
class OutsideTest(private val look: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun looks() = listOf("day", "night", "small").map { arrayOf<Any>(it) }
    }

    private val app get() = ApplicationProvider.getApplicationContext<Application>()

    @Before
    fun prepare() {
        val night = if (look == "night") "night" else "notnight"
        val size = if (look == "small") "w320dp-h533dp" else "w390dp-h844dp"
        org.robolectric.RuntimeEnvironment.setQualifiers("ar-rLY-ldrtl-$size-$night-xhdpi")
        app.zad.settings.update { it.copy(home = Home("بنغازي", "LY", Place(32.12, 20.07), "Africa/Tripoli"), introDone = true) }
    }

    private fun save(name: String, width: Int, height: Int, draw: (Canvas) -> Unit) {
        val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(picture).apply { drawColor(Color.rgb(120, 140, 135)); draw(this) }
        val file = File("build/screens/$name-$look.png")
        file.parentFile?.mkdirs()
        FileOutputStream(file).use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun View.lay(width: Int, height: Int, exact: Boolean) {
        val mode = if (exact) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST
        measure(View.MeasureSpec.makeMeasureSpec(width, mode), View.MeasureSpec.makeMeasureSpec(height, mode))
        layout(0, 0, measuredWidth, measuredHeight)
    }

    @Test
    fun widget() {
        val density = app.resources.displayMetrics.density
        for ((name, wide, high) in listOf(Triple("widgetHigh", 320, 160), Triple("widget", 300, 110), Triple("widgetLow", 250, 52))) {
            val options = Bundle().apply { putInt("appWidgetMinHeight", high) }
            val frame = FrameLayout(app)
            frame.addView(PrayerWidget.views(app, options).apply(app, frame))
            val w = (wide * density).toInt()
            val h = (high * density).toInt()
            frame.lay(w, h, exact = true)
            save(name, w + 40, h + 40) { it.translate(20f, 20f); frame.draw(it) }
        }
    }

    @Test
    fun bubble() {
        ShadowSettings.setCanDrawOverlays(true)
        val manager = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        fun views() = org.robolectric.shadow.api.Shadow.extract<org.robolectric.shadows.ShadowWindowManagerImpl>(manager).views.toList()
        val screen = app.resources.displayMetrics
        fun picture(name: String) = save(name, screen.widthPixels, screen.heightPixels) { canvas ->
            var y = 40f
            for (view in views()) {
                val asked = view.layoutParams as WindowManager.LayoutParams
                val width = if (asked.width > 0) asked.width else screen.widthPixels
                val height = if (asked.height > 0) asked.height else screen.heightPixels
                val mode = { n: Int -> if (n > 0) View.MeasureSpec.EXACTLY else View.MeasureSpec.AT_MOST }
                view.measure(View.MeasureSpec.makeMeasureSpec(width, mode(asked.width)), View.MeasureSpec.makeMeasureSpec(height, mode(asked.height)))
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                assertTrue("fits the screen", view.measuredWidth <= screen.widthPixels)
                canvas.save()
                canvas.translate((screen.widthPixels - view.measuredWidth) / 2f, y)
                view.draw(canvas)
                canvas.restore()
                y += view.measuredHeight + 30
            }
        }
        Reminder.chapter(app, morning = true)
        views().first().performClick()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        picture("bubbleMorning")
        Reminder.show(app, Event(EventType.SALAWAT, 0, CivilDate(2026, 12, 25), 1))
        picture("bubbleFriday")
        views().first().performClick()
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(1))
        picture("bubbleFridayOpen")
        Reminder.close()
    }
}
