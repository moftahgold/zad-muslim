package com.zadalmuslim.app.data

import org.tukaani.xz.XZInputStream
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream

/**
 * The whole mushaf of one riwayah, inside the app. tools/pack_mushaf.py makes the file: each juz is one
 * .xz stream of its pages, as split_mushaf.py makes them but before zlib. A juz is read at once, and the
 * last two stay in memory, so that turning a page within a juz costs nothing.
 */
internal class MushafBundle(private val open: () -> InputStream) {
    private val first = IntArray(JUZ)
    private val count = IntArray(JUZ)
    private val offset = LongArray(JUZ)
    private val length = IntArray(JUZ)
    private val sizes: IntArray

    /** The juz read last, newest first, as pairs of its index and its pages. */
    private val kept = ArrayList<Pair<Int, ByteArray>>(2)

    init {
        DataInputStream(open().buffered()).use { stream ->
            val magic = ByteArray(4).also(stream::readFully)
            if (String(magic, Charsets.US_ASCII) != "ZPK1") throw IOException("not a pack")
            val pages = stream.readUnsignedShort()
            if (stream.readUnsignedByte() != JUZ) throw IOException("not 30 juz")
            for (j in 0 until JUZ) {
                first[j] = stream.readUnsignedShort()
                count[j] = stream.readUnsignedShort()
                offset[j] = stream.readInt().toLong() and 0xFFFFFFFFL
                length[j] = stream.readInt()
            }
            sizes = IntArray(pages) { stream.readInt() }
        }
    }

    val pages: Int get() = sizes.size

    /** The bytes of a page as MushafPage.read takes them. Reads from storage, so call it away from the main thread. */
    fun page(number: Int): ByteArray {
        if (number !in 1..pages) throw IOException("no page $number")
        val j = (0 until JUZ).first { number < first[it] + count[it] }
        val juz = juz(j)
        var start = 0
        for (p in first[j] until number) start += sizes[p - 1]
        return juz.copyOfRange(start, start + sizes[number - 1])
    }

    private fun juz(j: Int): ByteArray {
        synchronized(kept) {
            kept.firstOrNull { it.first == j }?.let { return it.second }
        }
        val packed = ByteArray(length[j])
        open().use { stream ->
            var left = offset[j]
            while (left > 0) {
                val skipped = stream.skip(left)
                if (skipped <= 0) {
                    if (stream.read() < 0) throw EOFException()
                    left--
                } else {
                    left -= skipped
                }
            }
            DataInputStream(stream).readFully(packed)
        }
        val pages = XZInputStream(ByteArrayInputStream(packed), MEMORY_KIB).use { it.readBytes() }
        val wanted = (first[j] until first[j] + count[j]).sumOf { sizes[it - 1] }
        if (pages.size != wanted) throw IOException("juz ${j + 1} is ${pages.size} bytes, not $wanted")
        synchronized(kept) {
            kept.removeAll { it.first == j }
            kept.add(0, j to pages)
            while (kept.size > 2) kept.removeAt(kept.lastIndex)
        }
        return pages
    }

    private companion object {
        const val JUZ = 30

        /** The dictionary is 4 MB. More than this means a broken file. */
        const val MEMORY_KIB = 16 * 1024
    }
}
