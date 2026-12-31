package com.zadalmuslim.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One tile of a pattern, in dp, drawn as thin lines and repeated across and down. */
class PatternTile(val path: Path, val width: Float, val height: Float)

/**
 * The six Islamic patterns that a reader can choose in the settings. They are drawn in soft gold,
 * faint enough that they never tire the eye. The same shapes as in the approved pictures.
 */
object Patterns {
    val names = listOf("ثمانية", "سداسية", "مثمّنة", "دوائر", "وردة", "زليج")

    private val made = HashMap<Pair<Int, Float>, PatternTile>()

    /** The tile of pattern [kind], [size] dp wide (72 behind the screens, smaller in a preview). */
    fun tile(kind: Int, size: Float = 72f): PatternTile = synchronized(made) {
        made.getOrPut(kind to size) {
            when (kind) {
                1 -> hexagonal(size)
                2 -> octagons(size)
                3 -> circles(size)
                4 -> rosettes(size)
                5 -> zellij(size)
                else -> khatam(size)
            }
        }
    }

    /** A star of [points] points: its tips on [outer], the corners between them at [inner] times that. */
    private fun Path.star(c: Offset, outer: Float, points: Int = 8, inner: Float = KHATAM, turn: Float = 0f) {
        for (i in 0 until 2 * points) {
            val r = if (i % 2 == 0) outer else outer * inner
            val a = PI / points * i + turn
            val x = c.x + r * sin(a).toFloat()
            val y = c.y - r * cos(a).toFloat()
            if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun Path.polygon(c: Offset, r: Float, sides: Int, turn: Double) {
        for (k in 0 until sides) {
            val a = 2 * PI / sides * k + turn
            val x = c.x + r * sin(a).toFloat()
            val y = c.y - r * cos(a).toFloat()
            if (k == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
    }

    private fun Path.circle(c: Offset, r: Float) = addOval(Rect(c, r))

    private fun Path.line(a: Offset, b: Offset) {
        moveTo(a.x, a.y)
        lineTo(b.x, b.y)
    }

    private fun corners(w: Float, h: Float = w) = listOf(Offset(w / 2, h / 2), Offset(0f, 0f), Offset(w, 0f), Offset(0f, h), Offset(w, h))

    /** Eight pointed stars with crosses between them, as in the khatam. */
    private fun khatam(t: Float) = PatternTile(Path().apply {
        for (c in corners(t)) {
            star(c, t * 0.34f)
            star(c, t * 0.17f)
            circle(c, t * 0.05f)
        }
        line(Offset(t / 2, 0f), Offset(t / 2, t * 0.16f))
        line(Offset(t / 2, t), Offset(t / 2, t * 0.84f))
        line(Offset(0f, t / 2), Offset(t * 0.16f, t / 2))
        line(Offset(t, t / 2), Offset(t * 0.84f, t / 2))
    }, t, t)

    /** Six fold suns in hexagons. Twelve soft points, so that it never reads as two triangles. */
    private fun hexagonal(t: Float): PatternTile {
        val w = t * 0.9f
        val h = w * sqrt(3f)
        return PatternTile(Path().apply {
            for (c in corners(w, h)) {
                val r = w * 0.36f
                polygon(c, r * 1.12f, 6, PI / 6)
                star(c, r, points = 12, inner = 0.74f)
                circle(c, r * 0.32f)
            }
        }, w, h)
    }

    /** Octagons that touch, with an eight fold rosette in each and small stars where four meet. */
    private fun octagons(t: Float) = PatternTile(Path().apply {
        val c = Offset(t / 2, t / 2)
        polygon(c, (t / 2 / cos(PI / 8)).toFloat(), 8, PI / 8)
        star(c, t * 0.33f)
        star(c, t * 0.33f, turn = (PI / 8).toFloat())
        circle(c, t * 0.09f)
        for (k in corners(t).drop(1)) star(k, t * 0.12f)
    }, t, t)

    /** Circles that overlap into petals. */
    private fun circles(t: Float) = PatternTile(Path().apply {
        val h = t / 2
        for (c in corners(t) + listOf(Offset(h, 0f), Offset(0f, h), Offset(t, h), Offset(h, t))) circle(c, h)
        for (c in listOf(Offset(t / 4, t / 4), Offset(3 * t / 4, t / 4), Offset(t / 4, 3 * t / 4), Offset(3 * t / 4, 3 * t / 4))) circle(c, t * 0.06f)
    }, t, t)

    /** Twelve pointed roses in rings. */
    private fun rosettes(t: Float) = PatternTile(Path().apply {
        for (c in corners(t)) {
            star(c, t * 0.3f, points = 12, inner = 0.62f)
            circle(c, t * 0.11f)
            circle(c, t * 0.36f)
        }
    }, t, t)

    /** Diamonds with four pointed stars, as on the tiles of the Maghreb. */
    private fun zellij(t: Float) = PatternTile(Path().apply {
        val h = t / 2
        moveTo(0f, h); lineTo(h, 0f); lineTo(t, h); lineTo(h, t); close()
        moveTo(h * 0.5f, h); lineTo(h, h * 0.5f); lineTo(h * 1.5f, h); lineTo(h, h * 1.5f); close()
        for (c in corners(t).drop(1)) star(c, t * 0.2f, points = 4, inner = 0.38f)
        star(Offset(h, h), t * 0.12f, points = 4, inner = 0.38f)
    }, t, t)

    /** The inner corners of an eight pointed star made of two squares. */
    private val KHATAM = (cos(PI / 4) / cos(PI / 8)).toFloat()
}
