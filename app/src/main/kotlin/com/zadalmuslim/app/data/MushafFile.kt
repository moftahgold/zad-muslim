package com.zadalmuslim.app.data

import android.content.Context
import android.graphics.Path
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.FileChannel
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
)

/**
 * The pages of one riwayah, read straight from the installed app without unpacking it into memory.
 * tools/make_mushaf.py makes the file and describes its layout.
 */
class MushafFile private constructor(private val data: ByteBuffer) {
    private val pageTable = data.getInt(16)
    private val shapeTable = data.getInt(20)
    val pages: Int = data.getInt(8)

    init {
        require(data.getInt(0) == MAGIC && data.getInt(4) in 1..2) { "not a mushaf file" }
    }

    /** Whether the pages know which letters take the colours of tajweed. */
    val hasTajweed: Boolean = data.getInt(4) == 2

    /** With [tajweed] the coloured letters come apart from the text; without it they are part of it. */
    fun page(number: Int, tajweed: Boolean = false): MushafPage {
        require(number in 1..pages) { "page $number" }
        val r = Reader(data, data.getInt(pageTable + (number - 1) * 4))
        var known = r.unsigned()
        val titles = List(r.unsigned()) {
            val surah = r.unsigned()
            val top = r.unsigned()
            PageTitle(surah, top / UNIT, (top + r.unsigned()) / UNIT)
        }
        val ayahs = List(r.unsigned()) {
            PageAyah(r.unsigned(), r.unsigned(), List(r.unsigned()) {
                val left = r.unsigned()
                val top = r.unsigned()
                AyahBox(left / UNIT, top / UNIT, (left + r.unsigned()) / UNIT, (top + r.unsigned()) / UNIT)
            })
        }
        val paths = List(2) { ArrayList<Path>() }
        val names = List(titles.size) { Path() }
        val rules = ArrayList<Pair<Int, Path>>()
        var x = 0
        var y = 0
        repeat(r.unsigned()) {
            val kind = r.byte()
            val rule = if (kind and COLOURED != 0) r.byte() else -1
            val fill = if (kind and 4 != 0) Path.FillType.EVEN_ODD else Path.FillType.WINDING
            val isName = kind and 3 == NAME
            val isShown = kind and (if (tajweed) PLAIN_ONLY else TAJWEED_ONLY) == 0
            val path = Path()
            path.fillType = fill
            repeat(r.unsigned()) {
                val back = r.unsigned()
                val shape = if (back == 0) known++ else known - back
                x += r.signed()
                y += r.signed()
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
        val r = Reader(data, data.getInt(shapeTable + shape * 4))
        val segments = r.unsigned()
        val bits = r.at
        r.at += (segments + 7) / 8
        var x = x0
        var y = y0
        path.moveTo(x / UNIT, y / UNIT)
        for (i in 0 until segments) {
            val curve = data.get(bits + i / 8).toInt() shr (i % 8) and 1 == 1
            x += r.signed()
            y += r.signed()
            if (curve) {
                val x1 = x / UNIT
                val y1 = y / UNIT
                x += r.signed()
                y += r.signed()
                val x2 = x / UNIT
                val y2 = y / UNIT
                x += r.signed()
                y += r.signed()
                path.cubicTo(x1, y1, x2, y2, x / UNIT, y / UNIT)
            } else {
                path.lineTo(x / UNIT, y / UNIT)
            }
        }
        path.close()
    }

    /** Reads from a place of its own, so that pages can be read on several threads at once. */
    private class Reader(private val data: ByteBuffer, var at: Int) {
        fun byte(): Int = data.get(at++).toInt() and 0xFF

        fun unsigned(): Int {
            var value = 0
            var shift = 0
            while (true) {
                val b = byte()
                value = value or (b and 0x7F shl shift)
                if (b < 0x80) return value
                shift += 7
            }
        }

        fun signed(): Int = unsigned().let { (it ushr 1) xor -(it and 1) }
    }

    companion object {
        const val WIDTH = 345f
        const val HEIGHT = 550f
        private const val UNIT = 25f
        private const val NAME = 2
        private const val PLAIN_ONLY = 8
        private const val TAJWEED_ONLY = 16
        private const val COLOURED = 32
        private const val MAGIC = 0x53554D5A // ZMUS

        private val open = HashMap<Boolean, MushafFile>()

        @Synchronized
        fun open(context: Context, qalun: Boolean): MushafFile = open.getOrPut(qalun) {
            context.assets.openFd(if (qalun) "mushaf/qalun.mus" else "mushaf/hafs.mus").use { file ->
                file.createInputStream().use { stream ->
                    of(stream.channel.map(FileChannel.MapMode.READ_ONLY, file.startOffset, file.declaredLength))
                }
            }
        }

        internal fun of(data: ByteBuffer) = MushafFile(data.order(ByteOrder.LITTLE_ENDIAN))
    }
}
