package com.zadalmuslim.core

/**
 * Reads Mapbox vector tiles, the format street maps are sent in: a protobuf message with layers,
 * each with features that have tags and a drawing of their own. Only what a street map needs.
 */
object VectorTile {
    enum class Kind { POINT, LINE, AREA }

    interface Pen {
        /** Coordinates go from 0 to 1 over the tile, a little beyond at the edges. */
        fun move(x: Float, y: Float)
        fun line(x: Float, y: Float)
        fun close()
    }

    class Feature internal constructor(
        val layer: String,
        val kind: Kind,
        private val keys: List<String>,
        private val values: List<Any?>,
        private val tags: IntArray,
        private val shape: Bytes,
        private val extent: Float,
    ) {
        operator fun get(key: String): Any? {
            val wanted = keys.indexOf(key)
            if (wanted < 0) return null
            for (i in 0 until tags.size - 1 step 2) if (tags[i] == wanted) return values.getOrNull(tags[i + 1])
            return null
        }

        fun text(key: String): String? = get(key) as? String

        fun draw(pen: Pen) {
            val from = shape.copy()
            var x = 0
            var y = 0
            while (from.more()) {
                val command = from.varint().toInt()
                val count = command ushr 3
                when (command and 7) {
                    1, 2 -> repeat(count) {
                        x += from.zigzag()
                        y += from.zigzag()
                        if (command and 7 == 1) pen.move(x / extent, y / extent) else pen.line(x / extent, y / extent)
                    }
                    7 -> pen.close()
                    else -> throw IllegalArgumentException("command $command")
                }
            }
        }
    }

    /** Throws [IllegalArgumentException] when the bytes are not a whole tile. */
    fun read(bytes: ByteArray, layers: Set<String>, onFeature: (Feature) -> Unit) {
        try {
            val tile = Bytes(bytes, 0, bytes.size)
            tile.fields { field, wire -> if (field == 3 && wire == 2) layer(tile.part(), layers, onFeature) else tile.skip(wire) }
        } catch (e: IndexOutOfBoundsException) {
            throw IllegalArgumentException("a part of the tile is missing", e)
        }
    }

    private fun layer(layer: Bytes, wanted: Set<String>, onFeature: (Feature) -> Unit) {
        var name = ""
        var extent = 4096
        val keys = ArrayList<String>()
        val values = ArrayList<Any?>()
        val features = ArrayList<Bytes>()
        layer.fields { field, wire ->
            when (field) {
                1 -> name = layer.part().text()
                2 -> features += layer.part()
                3 -> keys += layer.part().text()
                4 -> values += value(layer.part())
                5 -> extent = layer.varint().toInt()
                else -> layer.skip(wire)
            }
        }
        if (name !in wanted) return
        for (feature in features) {
            var tags = IntArray(0)
            var kind = 0
            var shape: Bytes? = null
            feature.fields { field, wire ->
                when (field) {
                    2 -> tags = feature.part().varints()
                    3 -> kind = feature.varint().toInt()
                    4 -> shape = feature.part()
                    else -> feature.skip(wire)
                }
            }
            val drawing = shape ?: continue
            if (kind in 1..3) onFeature(Feature(name, Kind.entries[kind - 1], keys, values, tags, drawing, extent.toFloat()))
        }
    }

    private fun value(from: Bytes): Any? {
        var value: Any? = null
        from.fields { field, wire ->
            when (field) {
                1 -> value = from.part().text()
                4, 5 -> value = from.varint()
                6 -> value = from.zigzagLong()
                7 -> value = from.varint() != 0L
                else -> from.skip(wire)
            }
        }
        return value
    }
}

/** A stretch of a protobuf message. */
internal class Bytes(private val data: ByteArray, private var at: Int, private val end: Int) {
    init {
        if (at < 0 || end > data.size || at > end) throw IndexOutOfBoundsException()
    }

    fun copy() = Bytes(data, at, end)

    fun more(): Boolean = at < end

    inline fun fields(each: (field: Int, wire: Int) -> Unit) {
        while (more()) {
            val key = varint().toInt()
            each(key ushr 3, key and 7)
        }
    }

    fun varint(): Long {
        var value = 0L
        var shift = 0
        while (true) {
            if (at >= end || shift > 63) throw IndexOutOfBoundsException()
            val byte = data[at++].toInt()
            value = value or ((byte and 0x7f).toLong() shl shift)
            if (byte >= 0) return value
            shift += 7
        }
    }

    fun zigzagLong(): Long = varint().let { (it ushr 1) xor -(it and 1) }

    fun zigzag(): Int = zigzagLong().toInt()

    fun part(): Bytes {
        val size = varint()
        if (size < 0 || size > end - at) throw IndexOutOfBoundsException()
        return Bytes(data, at, at + size.toInt()).also { at += size.toInt() }
    }

    fun text(): String = String(data, at, end - at, Charsets.UTF_8)

    fun varints(): IntArray {
        val all = ArrayList<Int>()
        while (more()) all += varint().toInt()
        return all.toIntArray()
    }

    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> at += 8
            2 -> part()
            5 -> at += 4
            else -> throw IllegalArgumentException("wire type $wire")
        }
        if (at > end) throw IndexOutOfBoundsException()
    }
}
