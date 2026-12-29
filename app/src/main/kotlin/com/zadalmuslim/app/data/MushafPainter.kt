package com.zadalmuslim.app.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

/** How the user wants the pages to look. */
data class MushafLook(val style: Int, val paper: Int) {
    val ground: Int get() = GROUND[paper]
    val isDark: Boolean get() = paper == 3

    companion object {
        const val PLAIN = 0
        const val AYAHS = 1
        const val LINES = 2
        /** The letters in the colours of their rules. Only the pages of Hafs know them. */
        const val TAJWEED = 3

        val paperNames = listOf("أبيض", "كريمي", "أخضر", "ليلي")
        val GROUND = intArrayOf(0xFFFFFFFF.toInt(), 0xFFFBF4E3.toInt(), 0xFFE9F3EA.toInt(), 0xFF0F1A16.toInt())
    }
}

/** Draws pages. It only uses the plain canvas, so it can work away from the main thread. */
object MushafPainter {
    private val ayahShades = intArrayOf(
        Color.argb(43, 52, 150, 110), Color.argb(51, 226, 150, 40), Color.argb(43, 70, 130, 200), Color.argb(41, 200, 90, 120),
    )

    /**
     * The part of the page that starts at [left] and [top], in points, at [scale] pixels to a point.
     * The paper under the verse [lit], a surah and a number, is coloured.
     */
    fun draw(
        page: MushafPage, look: MushafLook, width: Int, height: Int, scale: Float, left: Float = 0f, top: Float = 0f, lit: Pair<Int, Int>? = null,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(look.ground)
        canvas.scale(scale, scale)
        canvas.translate(-left, -top)
        val seen = RectF(left, top, left + width / scale, top + height / scale)
        if (page.number <= 2) {
            // The two opening pages hold few and small lines, so they are drawn larger inside a frame.
            frame(canvas)
            canvas.scale(OPENING, OPENING, MushafFile.WIDTH / 2, OPENING_MIDDLE)
            canvas.translate(0f, OPENING_MIDDLE - if (page.number == 1) 270f else 268f)
            seen.set(0f, 0f, MushafFile.WIDTH, MushafFile.HEIGHT)
        }
        when (look.style) {
            MushafLook.AYAHS -> shadeAyahs(canvas, page)
            MushafLook.LINES -> shadeLines(canvas, page, look)
        }
        page.ayahs.find { it.surah == lit?.first && it.ayah == lit.second }?.let { light(canvas, it, look) }
        for (name in page.names) banner(canvas, boundsOf(name), if (page.number <= 2) 56f else 14f)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun fill(paths: List<Path>, color: Int) {
            paint.color = color
            for (path in paths) if (RectF.intersects(boundsOf(path), seen)) canvas.drawPath(path, paint)
        }
        fill(page.text, if (look.isDark) 0xFFECF3EE.toInt() else 0xFF17231E.toInt())
        for ((rule, path) in page.rules) fill(listOf(path), Tajweed.rules[rule].run { if (look.isDark) night else ink })
        fill(page.marks, if (look.isDark) 0xFFD9BC7E.toInt() else 0xFF8A6420.toInt())
        fill(page.names, 0xFFF3D9A4.toInt())
        return bitmap
    }

    /** Where a part of a verse lies on the drawn page, as the opening pages are drawn larger. */
    fun placed(page: Int, box: AyahBox): AyahBox {
        if (page > 2) return box
        val middle = if (page == 1) 270f else 268f
        fun x(at: Float) = MushafFile.WIDTH / 2 + (at - MushafFile.WIDTH / 2) * OPENING
        fun y(at: Float) = OPENING_MIDDLE + (at - middle) * OPENING
        return AyahBox(x(box.left), y(box.top), x(box.right), y(box.bottom))
    }

    @Suppress("DEPRECATION")
    private fun boundsOf(path: Path) = RectF().also { path.computeBounds(it, false) }

    private fun frame(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFFC3A05E.toInt()
        paint.style = Paint.Style.STROKE
        for ((inset, width) in listOf(10f to 1.6f, 14f to 0.7f, 26f to 0.7f)) {
            paint.strokeWidth = width
            canvas.drawRoundRect(inset, inset, MushafFile.WIDTH - inset, MushafFile.HEIGHT - inset, 6f, 6f, paint)
        }
        paint.style = Paint.Style.FILL
        val across = 13
        val down = 21
        for (i in 0..across) for (y in floatArrayOf(20f, MushafFile.HEIGHT - 20f)) {
            canvas.drawPath(star(20f + i * (MushafFile.WIDTH - 40f) / across, y, 4f), paint)
        }
        for (i in 1 until down) for (x in floatArrayOf(20f, MushafFile.WIDTH - 20f)) {
            canvas.drawPath(star(x, 20f + i * (MushafFile.HEIGHT - 40f) / down, 4f), paint)
        }
    }

    private fun shadeAyahs(canvas: Canvas, page: MushafPage) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (ayah in page.ayahs) {
            paint.color = ayahShades[(ayah.ayah - 1) % ayahShades.size]
            for (box in ayah.boxes) canvas.drawRoundRect(box.left, box.top + 0.6f, box.right, box.bottom - 0.6f, 4f, 4f, paint)
        }
    }

    private fun light(canvas: Canvas, ayah: PageAyah, look: MushafLook) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = if (look.isDark) 0xFF4F4020.toInt() else 0xFFF5D994.toInt()
        for (box in ayah.boxes) canvas.drawRoundRect(box.left, box.top, box.right, box.bottom, 4f, 4f, paint)
    }

    private fun shadeLines(canvas: Canvas, page: MushafPage, look: MushafLook) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = if (look.isDark) Color.argb(26, 255, 255, 255) else Color.argb(28, 17, 61, 62)
        val rows = page.ayahs.flatMap { it.boxes }.groupBy { (it.top / 6).toInt() }.toSortedMap().values.map { row ->
            row.minOf { it.top } to row.maxOf { it.bottom }
        }
        // On the opening pages the shade ends at the frame.
        val side = if (page.number <= 2) MushafFile.WIDTH / 2 - (MushafFile.WIDTH / 2 - 29f) / OPENING else 4f
        rows.forEachIndexed { i, (top, bottom) ->
            if (i % 2 == 0) canvas.drawRoundRect(side, top, MushafFile.WIDTH - side, bottom, 5f, 5f, paint)
        }
    }

    /** The name of a surah lies on a band in the colours of the app. */
    private fun banner(canvas: Canvas, name: RectF, side: Float) {
        val middle = name.centerY()
        val half = maxOf(15f, name.height() / 2 + 3.5f)
        val box = RectF(side, middle - half, MushafFile.WIDTH - side, middle + half)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = 0xFF113D3E.toInt()
        canvas.drawRoundRect(box, 7f, 7f, paint)
        paint.color = 0xFFC3A05E.toInt()
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 0.9f
        box.inset(2.4f, 2.4f)
        canvas.drawRoundRect(box, 5f, 5f, paint)
        // A small star at each side, as in the pattern of the screens.
        paint.style = Paint.Style.FILL
        for (x in floatArrayOf(box.left + 14f, box.right - 14f)) canvas.drawPath(star(x, middle, 5.6f), paint)
    }

    private fun star(x: Float, y: Float, size: Float): Path {
        val star = Path()
        for (i in 0 until 16) {
            val r = if (i % 2 == 0) size else size * 0.6f
            val a = Math.PI * i / 8
            val px = x + (r * cos(a)).toFloat()
            val py = y + (r * sin(a)).toFloat()
            if (i == 0) star.moveTo(px, py) else star.lineTo(px, py)
        }
        star.close()
        return star
    }

    private const val OPENING = 1.34f
    private const val OPENING_MIDDLE = MushafFile.HEIGHT / 2
}
