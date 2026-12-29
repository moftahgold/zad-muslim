package com.zadalmuslim.app.data

import android.graphics.Path
import kotlin.math.abs

/** A part of a page that belongs to a verse, in points of a page that is 345 by 550. */
class AyahBox(val left: Float, val top: Float, val right: Float, val bottom: Float)

class PageAyah(val surah: Int, val ayah: Int, val boxes: List<AyahBox>)

class PageTitle(val surah: Int, val top: Float, val bottom: Float)

/** One page of the mushaf as outlines, sharp at every size. */
class MushafPage(
    val number: Int,
    val titles: List<PageTitle>,
    val ayahs: List<PageAyah>,
    val text: List<Path>,
    val marks: List<Path>,
    /** The written names of the surahs, one for each of [titles]. */
    val names: List<Path>,
    /** The letters that a rule of tajweed colours, by their place in [Tajweed.rules]. */
    val rules: List<Pair<Int, Path>> = emptyList(),
) {
    companion object {
        const val WIDTH = 345f
        const val HEIGHT = 550f

        /**
         * Reads a page as tools/split_mushaf.py lays it out.
         * With [tajweed] the coloured letters come apart from the text; without it they are part of it.
         */
        fun read(number: Int, data: ByteArray, tajweed: Boolean): MushafPage = PageReader(data).page(number, tajweed)
    }
}

private const val UNIT = 25f
private const val NAME = 2
private const val EVEN_ODD = 4
private const val PLAIN_ONLY = 8
private const val TAJWEED_ONLY = 16
private const val COLOURED = 32

private class PageReader(private val data: ByteArray) {
    private var at = 0

    /** Where each outline begins. They stand before the page itself, one after the other. */
    private val shapes = IntArray(unsigned()).also { starts ->
        for (i in starts.indices) {
            starts[i] = at
            val segments = unsigned()
            val bits = at
            at += (segments + 7) / 8
            repeat(2 * (0 until segments).sumOf { if (isCurve(bits, it)) 3 else 1 }) { unsigned() }
        }
    }

    fun page(number: Int, tajweed: Boolean): MushafPage {
        val titles = List(unsigned()) {
            val surah = unsigned()
            val top = unsigned()
            PageTitle(surah, top / UNIT, (top + unsigned()) / UNIT)
        }
        val ayahs = List(unsigned()) {
            PageAyah(unsigned(), unsigned(), List(unsigned()) {
                val left = unsigned()
                val top = unsigned()
                AyahBox(left / UNIT, top / UNIT, (left + unsigned()) / UNIT, (top + unsigned()) / UNIT)
            })
        }
        val paths = List(2) { ArrayList<Path>() }
        val names = List(titles.size) { Path() }
        val rules = ArrayList<Pair<Int, Path>>()
        var known = 0
        var x = 0
        var y = 0
        repeat(unsigned()) {
            val kind = byte()
            val rule = if (kind and COLOURED != 0) byte() else -1
            val fill = if (kind and EVEN_ODD != 0) Path.FillType.EVEN_ODD else Path.FillType.WINDING
            val isName = kind and 3 == NAME
            val isShown = kind and (if (tajweed) PLAIN_ONLY else TAJWEED_ONLY) == 0
            val path = Path()
            path.fillType = fill
            repeat(unsigned()) {
                val back = unsigned()
                val shape = if (back == 0) known++ else known - back
                x += signed()
                y += signed()
                if (!isShown) return@repeat
                if (isName) {
                    val i = titles.indices.minBy { abs(y / UNIT - (titles[it].top + titles[it].bottom) / 2) }
                    names[i].fillType = fill
                    add(shape, x, y, names[i])
                } else {
                    add(shape, x, y, path)
                }
            }
            if (isShown && !isName) if (tajweed && rule >= 0) rules += rule to path else paths[kind and 3] += path
        }
        return MushafPage(number, titles, ayahs, paths[0], paths[1], names, rules)
    }

    private fun add(shape: Int, x0: Int, y0: Int, path: Path) {
        val back = at
        at = shapes[shape]
        val segments = unsigned()
        val bits = at
        at += (segments + 7) / 8
        var x = x0
        var y = y0
        path.moveTo(x / UNIT, y / UNIT)
        for (i in 0 until segments) {
            x += signed()
            y += signed()
            if (isCurve(bits, i)) {
                val x1 = x / UNIT
                val y1 = y / UNIT
                x += signed()
                y += signed()
                val x2 = x / UNIT
                val y2 = y / UNIT
                x += signed()
                y += signed()
                path.cubicTo(x1, y1, x2, y2, x / UNIT, y / UNIT)
            } else {
                path.lineTo(x / UNIT, y / UNIT)
            }
        }
        path.close()
        at = back
    }

    private fun isCurve(bits: Int, segment: Int) = data[bits + segment / 8].toInt() shr (segment % 8) and 1 == 1

    private fun byte(): Int = data[at++].toInt() and 0xFF

    private fun unsigned(): Int {
        var value = 0
        var shift = 0
        while (true) {
            val b = byte()
            value = value or (b and 0x7F shl shift)
            if (b < 0x80) return value
            shift += 7
        }
    }

    private fun signed(): Int = unsigned().let { (it ushr 1) xor -(it and 1) }
}
