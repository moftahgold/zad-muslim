package com.zadalmuslim.app.alarm

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val GOLD = 0xFFC9A45A.toInt()
private const val GOLD_PALE = 0xFFF1DDA8.toInt()

/** An eight pointed star of two squares, the khatam of the patterns in the app. */
private fun Path.khatam(cx: Float, cy: Float, r: Float) {
    val inner = (r * cos(PI / 4) / cos(PI / 8)).toFloat()
    for (i in 0 until 16) {
        val rr = if (i % 2 == 0) r else inner
        val a = PI / 8 * i
        val x = cx + rr * sin(a).toFloat()
        val y = cy - rr * cos(a).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * The round face of the bubble: the colour of the app from one corner to the other, a faint gold khatam,
 * a ring of gold that shines on one side, and a small sun for the morning adhkar or a moon for the evening.
 */
internal class BubbleFace(private val color: Int, private val deep: Int, private val morning: Boolean?, private val density: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val badge = Paint(Paint.ANTI_ALIAS_FLAG)
    private val star = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val cx = b.exactCenterX()
        val cy = b.exactCenterY()
        val ring = 2.5f * density
        val r = min(b.width(), b.height()) / 2f - ring
        fill.shader = LinearGradient(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), color, deep, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, r, fill)

        star.reset()
        star.khatam(cx, cy, r * 0.8f)
        star.khatam(cx, cy, r * 0.42f)
        line.shader = null
        line.color = GOLD
        line.alpha = 70
        line.strokeWidth = 1f * density
        canvas.drawPath(star, line)

        line.alpha = 255
        line.strokeWidth = ring
        line.shader = SweepGradient(cx, cy, intArrayOf(GOLD_PALE, GOLD, GOLD_PALE, GOLD, GOLD_PALE), null)
        canvas.drawCircle(cx, cy, r, line)

        if (morning != null) {
            val br = r * 0.3f
            val bx = cx - r * 0.7f
            val by = cy + r * 0.7f
            badge.color = 0xFFFFFFFF.toInt()
            canvas.drawCircle(bx, by, br, badge)
            badge.color = GOLD
            if (morning) {
                canvas.drawCircle(bx, by, br * 0.42f, badge)
            } else {
                canvas.drawCircle(bx, by, br * 0.55f, badge)
                badge.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(bx + br * 0.28f, by - br * 0.2f, br * 0.48f, badge)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** The panel of the bubble: glass with a bright rim, and a band of the khatam in soft gold across its top. */
internal class PanelGround(private val radius: Float, private val color: Int, private val density: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE6ECEA.toInt() }
    private val pattern = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = GOLD }
    private val shape = Path()
    private val stars = Path()

    override fun draw(canvas: Canvas) {
        val box = RectF(bounds)
        shape.reset()
        shape.addRoundRect(box, radius, radius, Path.Direction.CW)
        fill.shader = LinearGradient(0f, box.top, 0f, box.bottom, intArrayOf(blend(0x24), 0xFAFFFFFF.toInt(), 0xF5F7F9F8.toInt()), floatArrayOf(0f, 0.25f, 1f), Shader.TileMode.CLAMP)
        canvas.drawPath(shape, fill)

        val step = 36f * density
        val band = 46f * density
        stars.reset()
        var x = box.left + step / 2
        while (x < box.right + step) {
            stars.khatam(x, box.top + band / 2 - 4 * density, step * 0.36f)
            x += step
        }
        canvas.save()
        canvas.clipPath(shape)
        canvas.clipRect(box.left, box.top, box.right, box.top + band)
        pattern.strokeWidth = 1f * density
        pattern.shader = LinearGradient(0f, box.top, 0f, box.top + band, 0x55C9A45A, 0x00C9A45A, Shader.TileMode.CLAMP)
        canvas.drawPath(stars, pattern)
        canvas.restore()

        rim.strokeWidth = 1f * density
        canvas.drawPath(shape, rim)
    }

    private fun blend(alpha: Int): Int = (alpha shl 24) or (color and 0xFFFFFF)

    override fun setAlpha(alpha: Int) {
        fill.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fill.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/** How much of the adhkar of this time is read, as a thin line of the colour of the app. */
internal class Bar(context: Context, private val color: Int, private val track: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    var part = 0f
        set(value) {
            field = value.coerceIn(0f, 1f)
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        layoutDirection = LAYOUT_DIRECTION_RTL
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        box.set(0f, 0f, width.toFloat(), h)
        paint.color = track
        canvas.drawRoundRect(box, h / 2, h / 2, paint)
        if (part > 0f) {
            // Fills from the right, as the text is read.
            box.set(width * (1 - part), 0f, width.toFloat(), h)
            paint.color = color
            canvas.drawRoundRect(box, h / 2, h / 2, paint)
        }
    }
}
