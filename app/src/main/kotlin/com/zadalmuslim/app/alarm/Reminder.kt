package com.zadalmuslim.app.alarm

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.UserManager
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import com.zadalmuslim.app.ui.accents
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.Adhkar
import com.zadalmuslim.app.data.Chapter
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.EventType
import com.zadalmuslim.core.MINUTE_MS
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The adhkar bubble: a small round button over whatever the user is doing, that opens into a card
 * with one dhikr at a time. Without the permission to draw over other apps, or while the phone is
 * locked, a notification says the same.
 */
object Reminder {
    private val short = listOf(
        "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ، سُبْحَانَ اللَّهِ الْعَظِيمِ",
        "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ",
        "أَسْتَغْفِرُ اللَّهَ وَأَتُوبُ إِلَيْهِ",
        "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ",
        "سُبْحَانَ اللَّهِ، وَالْحَمْدُ لِلَّهِ، وَلَا إِلَهَ إِلَّا اللَّهُ، وَاللَّهُ أَكْبَرُ",
    )
    private const val SALAWAT = "اللَّهُمَّ صَلِّ وَسَلِّمْ عَلَى نَبِيِّنَا مُحَمَّدٍ"

    @SuppressLint("StaticFieldLeak") // Holds the application context only.
    private var bubble: Bubble? = null

    fun allowed(context: Context): Boolean = Settings.canDrawOverlays(context)

    fun show(context: Context, event: Event) {
        val chapterEvent = event.type == EventType.MORNING || event.type == EventType.EVENING
        // During the adhan a bubble would cover its buttons.
        val adhan = AdhanService.flow.value?.playing == true
        val usable = unlocked(context) && !adhan
        // The notification stays for a locked phone. Over an open one the bubble is enough.
        if (chapterEvent && !(usable && allowed(context))) Notices.adhkar(context, event.type)
        if (adhan || !allowed(context) || !userUnlocked(context) || (!chapterEvent && !usable)) return
        when (event.type) {
            EventType.MORNING, EventType.EVENING -> chapter(context, event.type == EventType.MORNING)
            EventType.SALAWAT -> open(context, Content.Short("يوم الجمعة", SALAWAT))
            else -> open(context, Content.Short("ذكر", short[(event.at / (60 * MINUTE_MS) % short.size).toInt()]))
        }
    }

    fun chapter(context: Context, morning: Boolean) {
        val adhkar = Adhkar.load(context)
        open(context, Content.Reading(if (morning) adhkar.morning else adhkar.evening, adhkar, morning))
    }

    private fun open(context: Context, content: Content) {
        close()
        bubble = try {
            Bubble(context.applicationContext, content, ::close).also { it.show() }
        } catch (e: WindowManager.BadTokenException) {
            Log.w("Reminder", "bubble refused", e)
            null
        } catch (e: SecurityException) {
            Log.w("Reminder", "bubble refused", e)
            null
        }
    }

    /** Takes the bubble off the screen of the adhan. Morning and evening adhkar go on waiting in a notification. */
    fun makeWay(context: Context) {
        val waiting = bubble?.content as? Content.Reading
        close()
        if (waiting != null) Notices.adhkar(context, if (waiting.morning) EventType.MORNING else EventType.EVENING)
    }

    fun close() {
        bubble?.remove()
        bubble = null
    }

    private fun unlocked(context: Context): Boolean {
        val power = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val guard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return power.isInteractive && !guard.isKeyguardLocked
    }

    /** Before the first unlock after a restart the reading progress cannot be read. */
    private fun userUnlocked(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.N ||
            (context.getSystemService(Context.USER_SERVICE) as UserManager).isUserUnlocked

    internal sealed interface Content {
        val title: String

        class Short(override val title: String, val text: String) : Content

        class Reading(val chapter: Chapter, val adhkar: Adhkar, val morning: Boolean) : Content {
            override val title: String get() = chapter.title
        }
    }
}

/** Drawn with plain views: it lives outside any activity, and must be light enough for a sleeping phone. */
internal class Bubble(
    private val context: Context,
    val content: Reminder.Content,
    private val onClose: () -> Unit,
) {
    private val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private val plex = ResourcesCompat.getFont(context, R.font.plex_medium) ?: Typeface.DEFAULT
    private val plexBold = ResourcesCompat.getFont(context, R.font.plex_semibold) ?: Typeface.DEFAULT_BOLD
    private val naskh = ResourcesCompat.getFont(context, R.font.naskh) ?: Typeface.DEFAULT

    // The colour that the reader chose for the app, so that the bubble looks like the app it comes from.
    private val chosen = accents.getOrElse(context.zad.settings.current.accent) { accents[0] }
    private val PETROL = chosen.color.toArgb()
    private val DEEP = lerp(chosen.color, androidx.compose.ui.graphics.Color.Black, 0.28f).toArgb()
    private val TINT = ColorUtils.setAlphaComponent(PETROL, 0x1C)
    private val morning = (content as? Reminder.Content.Reading)?.morning

    private val button = ImageView(context).apply {
        setImageResource(R.drawable.ic_beads)
        imageTintList = ColorStateList.valueOf(Color.WHITE)
        setPadding(dp(19), dp(19), dp(19), dp(19))
        background = BubbleFace(PETROL, DEEP, morning, density)
        elevation = dp(6).toFloat()
        contentDescription = "${content.title}، اضغط لتفتحها، واسحبها إلى الأسفل لتخفيها"
    }
    private val label = text(14f, plexBold, PETROL).apply {
        setPadding(dp(16), dp(10), dp(16), dp(10))
        background = card(dp(18).toFloat())
        elevation = dp(4).toFloat()
        maxWidth = dp(220)
        maxLines = 2
    }
    private val bin = text(15f, plexBold, PETROL).apply {
        text = "اترك الفقاعة هنا لتخفيها"
        gravity = Gravity.CENTER
        background = card(dp(28).toFloat())
        elevation = dp(4).toFloat()
        setPadding(dp(24), dp(16), dp(24), dp(16))
    }
    private var panel: View? = null
    private val place = window(dp(SIZE), dp(SIZE)).apply {
        gravity = Gravity.TOP or Gravity.LEFT
        x = screenWidth() - dp(SIZE + 12)
        y = (screenHeight() * 0.55f).toInt()
    }

    fun show() {
        button.setOnTouchListener(Drag())
        button.setOnClickListener { if (panel == null) openPanel() else closePanel() }
        windows.addView(button, place)
        label.text = when (content) {
            is Reminder.Content.Short -> content.text
            is Reminder.Content.Reading -> "حان وقت ${content.title}"
        }
        if (content is Reminder.Content.Short) {
            label.typeface = naskh
            label.textSize = 17f
        }
        windows.addView(label, labelPlace())
        handler.postDelayed({ drop(label) }, LABEL_MS)
        handler.postDelayed(onClose, if (content is Reminder.Content.Short) SHORT_MS else READING_MS)
    }

    fun remove() {
        handler.removeCallbacksAndMessages(null)
        listOfNotNull(button, label, bin, panel).forEach(::drop)
        panel = null
    }

    private fun openPanel() {
        drop(label)
        if (content is Reminder.Content.Reading) Notices.cancelAdhkar(context)
        handler.removeCallbacksAndMessages(null)
        handler.postDelayed(onClose, READING_MS)
        val view = when (content) {
            is Reminder.Content.Short -> shortPanel(content)
            is Reminder.Content.Reading -> readingPanel(content)
        }
        val width = minOf(screenWidth() - dp(24), dp(420))
        val spot = window(width, WindowManager.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Above the button when there is room, or else below it.
            y = if (place.y > screenHeight() / 2) (place.y - dp(320)).coerceAtLeast(dp(40)) else place.y + dp(SIZE + 10)
        }
        panel = view
        windows.addView(view, spot)
        view.alpha = 0f
        view.translationY = dp(18).toFloat()
        view.animate().alpha(1f).translationY(0f).setDuration(200).start()
    }

    private fun closePanel() {
        panel?.let(::drop)
        panel = null
    }

    private fun shortPanel(content: Reminder.Content.Short): View = panel(content.title, "") {
        addView(body(content.text))
        addView(row(action("قرأت", main = true) { onClose() }, action("افتح الأذكار", main = false) { openApp(null) }))
    }

    private fun readingPanel(content: Reminder.Content.Reading): View {
        val chapter = content.chapter
        val progress = context.zad.progress
        fun counts() = progress.current.counts[chapter.index] ?: List(chapter.items.size) { 0 }
        fun next() = counts().let { c -> chapter.items.indices.firstOrNull { c[it] < chapter.items[it].times } }

        val place = text(14f, plex, MUTED)
        val bar = Bar(context, PETROL, TINT)
        val dhikr = body("")
        val done = action("", main = true) {}
        fun draw() {
            val i = next()
            bar.part = counts().withIndex().sumOf { (k, c) -> minOf(c, chapter.items[k].times) }.toFloat() /
                chapter.items.sumOf { it.times }.coerceAtLeast(1)
            if (i == null) {
                place.text = ""
                dhikr.text = "أتممت ${chapter.title}، تقبّل الله منك"
                done.text = "تم"
                return
            }
            val item = chapter.items[i]
            place.text = "${i + 1} من ${chapter.items.size}"
            dhikr.text = item.text
            done.text = if (item.times == 1) "قرأت" else "قرأت ${counts()[i]} من ${item.times}"
        }
        done.setOnClickListener {
            val i = next()
            if (i == null) {
                onClose()
            } else {
                progress.count(chapter, i, counts()[i] + 1, content.adhkar)
                draw()
            }
        }
        draw()
        val open = action("افتح الأذكار", main = false) {
            openApp(if (content.morning) MainActivity.OPEN_MORNING else MainActivity.OPEN_EVENING)
        }
        return panel(content.title, place) {
            addView(bar, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(6)).apply { topMargin = dp(4) })
            addView(
                object : android.widget.ScrollView(context) {
                    override fun onMeasure(widthSpec: Int, heightSpec: Int) = super.onMeasure(
                        widthSpec,
                        View.MeasureSpec.makeMeasureSpec((screenHeight() * 0.32f).toInt(), View.MeasureSpec.AT_MOST),
                    )
                }.apply { addView(dhikr) },
            )
            addView(row(done, open))
        }
    }

    private fun panel(title: String, note: Any, fill: LinearLayout.() -> Unit): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        background = PanelGround(dp(22).toFloat(), PETROL, density)
        elevation = dp(10).toFloat()
        setPadding(dp(18), dp(14), dp(18), dp(18))
        addView(
            LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                addView(text(17f, plexBold, INK).apply { text = title })
                val side = note as? TextView ?: text(14f, plex, MUTED).apply { text = note.toString() }
                side.setPaddingRelative(dp(8), 0, dp(8), 0)
                addView(side, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(
                    ImageView(context).apply {
                        setImageResource(R.drawable.ic_close)
                        imageTintList = ColorStateList.valueOf(INK)
                        setPadding(dp(13), dp(13), dp(13), dp(13))
                        background = pressable(TINT, dp(24).toFloat())
                        contentDescription = "أغلق"
                        setOnClickListener { onClose() }
                    },
                    LinearLayout.LayoutParams(dp(48), dp(48)),
                )
            },
        )
        fill()
    }

    private fun body(value: String) = text(23f, naskh, INK).apply {
        text = value
        gravity = Gravity.CENTER
        setLineSpacing(0f, 1.25f)
        setPadding(0, dp(8), 0, dp(12))
    }

    private fun row(vararg actions: View) = LinearLayout(context).apply {
        actions.forEachIndexed { i, view ->
            addView(view, LinearLayout.LayoutParams(0, dp(52), 1f).apply { if (i > 0) marginStart = dp(8) })
        }
    }

    private fun action(name: String, main: Boolean, onClick: () -> Unit) =
        text(16f, if (main) plexBold else plex, if (main) GOLD_LIGHT else PETROL).apply {
            text = name
            gravity = Gravity.CENTER
            background = if (main) {
                RippleDrawable(
                    ColorStateList.valueOf(0x33FFFFFF),
                    GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(PETROL, DEEP)).apply { cornerRadius = dp(16).toFloat() },
                    null,
                )
            } else {
                RippleDrawable(
                    ColorStateList.valueOf(0x22000000),
                    GradientDrawable().apply { cornerRadius = dp(16).toFloat(); setColor(TINT); setStroke(dp(1), ColorUtils.setAlphaComponent(PETROL, 0x33)) },
                    null,
                )
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun text(size: Float, face: Typeface, color: Int) = TextView(context).apply {
        textSize = size
        typeface = face
        setTextColor(color)
        includeFontPadding = false
        textDirection = View.TEXT_DIRECTION_RTL
    }

    private fun openApp(open: String?) {
        context.startActivity(
            Intent(context, MainActivity::class.java).putExtra(MainActivity.OPEN, open).setAction("open:$open")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        onClose()
    }

    /** Follows the finger, goes to the nearer edge when let go, and disappears when dropped at the bottom. */
    private inner class Drag : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var startX = 0f
        private var startY = 0f
        private var fromX = 0
        private var fromY = 0
        private var moved = false

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = event.rawX
                    startY = event.rawY
                    fromX = place.x
                    fromY = place.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - startX
                    val dy = event.rawY - startY
                    if (!moved && hypot(dx, dy) > slop) {
                        moved = true
                        closePanel()
                        drop(label)
                        windows.addView(
                            bin,
                            window(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply {
                                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                                y = dp(48)
                            },
                        )
                    }
                    if (moved) {
                        place.x = (fromX + dx).toInt().coerceIn(0, screenWidth() - dp(SIZE))
                        place.y = (fromY + dy).toInt().coerceIn(0, screenHeight() - dp(SIZE))
                        windows.updateViewLayout(button, place)
                        bin.alpha = if (overBin()) 1f else 0.75f
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        view.performClick()
                    } else {
                        drop(bin)
                        if (overBin()) {
                            onClose()
                        } else {
                            place.x = if (place.x + dp(SIZE) / 2 < screenWidth() / 2) dp(12) else screenWidth() - dp(SIZE + 12)
                            windows.updateViewLayout(button, place)
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> drop(bin)
            }
            return true
        }

        private fun overBin(): Boolean =
            place.y > screenHeight() - dp(SIZE + 130) && abs(place.x + dp(SIZE) / 2 - screenWidth() / 2) < dp(130)
    }

    private fun labelPlace() = window(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply {
        gravity = Gravity.TOP or Gravity.RIGHT
        x = dp(SIZE + 20)
        y = place.y + dp(12)
        flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
    }

    private fun window(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        },
        // Never takes the keyboard or touches meant for the app below.
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT,
    ).apply { title = "zad" }

    private fun drop(view: View) {
        if (view.isAttachedToWindow || view.parent != null) windows.removeViewImmediate(view)
    }

    /** Glass on whatever lies under the bubble: almost white, with a bright rim. */
    private fun card(radius: Float) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xF7FFFFFF.toInt(), 0xEDF6F8F7.toInt())).apply {
        cornerRadius = radius
        setStroke(dp(1), LINE)
    }

    private fun pressable(color: Int, radius: Float) = RippleDrawable(
        ColorStateList.valueOf(0x33C3A05E),
        GradientDrawable().apply { cornerRadius = radius; setColor(color) },
        null,
    )

    private fun screenWidth(): Int = context.resources.displayMetrics.widthPixels

    private fun screenHeight(): Int = context.resources.displayMetrics.heightPixels

    private fun dp(value: Int): Int = (value * density + 0.5f).toInt()

    private companion object {
        const val SIZE = 66
        const val LABEL_MS = 7_000L
        const val SHORT_MS = 2 * MINUTE_MS
        const val READING_MS = 45 * MINUTE_MS
        val GOLD_LIGHT = Color.parseColor("#F6DFA6")
        val INK = Color.parseColor("#16302A")
        val MUTED = Color.parseColor("#56635D")
        val LINE = Color.parseColor("#E6ECEA")
    }
}
