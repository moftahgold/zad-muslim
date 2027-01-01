package com.zadalmuslim.app.data

import android.content.Context
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.Qibla
import java.io.ByteArrayInputStream
import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.InflaterInputStream
import kotlin.math.floor

/** [name] is empty when only the building is known. */
data class Mosque(val name: String, val place: Place) {
    val title: String get() = name.ifEmpty { "مسجد" }
}

/**
 * Mosques of the world inside the app, so that they are found in airplane mode too, and the search
 * never leaves the phone. From Overture Maps and OpenStreetMap, see tools/mosques.py.
 *
 * The file is a grid of half degrees. Only the squares around a place are read.
 */
class Mosques(private val open: () -> InputStream) {
    private class Square(val key: Int, val from: Int, val size: Int)

    private val squares: Map<Int, Square> by lazy {
        DataInputStream(open().buffered()).use { file ->
            require(file.readInt() == MAGIC) { "not a file of mosques" }
            val count = file.readInt()
            var from = 8 + count * 8
            (0 until count).associate {
                val square = Square(file.readInt(), from, file.readInt())
                from += square.size
                square.key to square
            }
        }
    }
    private val read = HashMap<Int, List<Mosque>>()

    /** All mosques up to about 50 kilometres away, and some farther ones. Not for the main thread. */
    @Synchronized
    fun around(place: Place): List<Mosque> {
        val row = floor(place.latitude * 2).toInt()
        val column = floor(place.longitude * 2).toInt()
        val wanted = (-1..1).flatMap { y -> (-1..1).map { x -> key(row + y, column + x) } }.distinct()
        read.keys.retainAll(wanted.toSet())
        return wanted.flatMap { key -> read.getOrPut(key) { squares[key]?.let(::load).orEmpty() } }
    }

    private fun load(square: Square): List<Mosque> {
        val packed = ByteArray(square.size)
        open().use { file ->
            var left = square.from.toLong()
            while (left > 0) left -= file.skip(left).also { check(it > 0) }
            DataInputStream(file).readFully(packed)
        }
        val row = (square.key shr 16)
        val column = (square.key and 0xffff) - 360
        val from = InflaterInputStream(ByteArrayInputStream(packed)).buffered()
        var latitude = 0
        val unit = 1e-5
        return List(from.varint()) {
            latitude += from.varint()
            val longitude = from.varint()
            val name = ByteArray(from.varint())
            DataInputStream(from).readFully(name)
            Mosque(String(name, Charsets.UTF_8), Place(row / 2.0 - 90 + latitude * unit, column / 2.0 + longitude * unit))
        }
    }

    private fun InputStream.varint(): Int {
        var value = 0
        var shift = 0
        while (true) {
            val byte = read()
            check(byte >= 0)
            value = value or ((byte and 0x7f) shl shift)
            if (byte < 0x80) return value
            shift += 7
        }
    }

    companion object {
        private const val MAGIC = 0x5a4d5331

        private fun key(row: Int, column: Int): Int = ((row + 180) shl 16) or ((column + 360 + 720) % 720)

        @Volatile
        private var shared: Mosques? = null

        fun get(context: Context): Mosques = shared ?: synchronized(this) {
            val assets = context.applicationContext.assets
            shared ?: Mosques { assets.open("mosques.mus") }.also { shared = it }
        }

        /** [more] without the ones that [known] already has. */
        /**
         * [known] with those of [more] that are not in it already. A mosque near the edge of a square of the street map
         * comes in the squares on both sides, so [more] is cleared of its own doubles too: the same mosque twice made
         * the list of mosques close the app as soon as it was scrolled to the second one.
         */
        fun together(known: List<Mosque>, more: List<Mosque>): List<Mosque> {
            val all = known.toMutableList()
            for (new in more) if (all.none { Qibla.distanceKm(it.place, new.place) < 0.06 }) all += new
            return all
        }

        fun nearest(all: List<Mosque>, from: Place, limit: Int): List<Pair<Mosque, Int>> =
            all.map { it to (Qibla.distanceKm(from, it.place) * 1000).toInt() }.sortedBy { it.second }.take(limit)
    }
}
