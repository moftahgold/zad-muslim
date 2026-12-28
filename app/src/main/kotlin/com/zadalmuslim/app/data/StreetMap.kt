package com.zadalmuslim.app.data

import android.content.Context
import android.util.LruCache
import com.zadalmuslim.app.BuildConfig
import com.zadalmuslim.core.DAY_MS
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.VectorTile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.ln
import kotlin.math.sinh
import kotlin.math.tan

/** A square of the map: at each [zoom] the world is 2^zoom squares wide. */
data class TileId(val zoom: Int, val x: Int, val y: Int)

/** Where places lie on a map of the world whose sides are 1. */
object Mercator {
    fun x(place: Place): Double = (place.longitude + 180) / 360

    fun y(place: Place): Double {
        val latitude = Math.toRadians(place.latitude.coerceIn(-85.0, 85.0))
        return (1 - ln(tan(latitude) + 1 / kotlin.math.cos(latitude)) / PI) / 2
    }

    fun place(x: Double, y: Double) = Place(Math.toDegrees(atan(sinh(PI * (1 - 2 * y)))), x * 360 - 180)
}

/**
 * Streets from OpenFreeMap, which any app may use without a key. This is the only thing in the app
 * that needs a connection. What was seen once is kept on the phone, so a known area also opens
 * without one.
 */
class StreetMap(private val folder: File, private val download: (String) -> ByteArray?) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val line = Semaphore(4)
    private val addressLock = Mutex()
    private var address: String? = null
    private val parsed = LruCache<TileId, Drawing>(24)
    private val running = HashMap<TileId, Deferred<Drawing?>>()

    /** Null when it is neither on the phone nor to be had now. */
    suspend fun tile(id: TileId): Drawing? {
        parsed.get(id)?.let { return it }
        val job = synchronized(running) {
            running.getOrPut(id) {
                scope.async {
                    try {
                        load(id)?.also { parsed.put(id, it) }
                    } finally {
                        synchronized(running) { running.remove(id) }
                    }
                }
            }
        }
        return job.await()
    }

    /**
     * Mosques on the street map within a kilometre or more. Volunteers add new ones every day, so
     * some are not in the list inside the app yet.
     */
    suspend fun mosquesNear(place: Place): List<Mosque> = coroutineScope {
        val count = 1 shl DEEPEST
        val x = Mercator.x(place) * count
        val y = Mercator.y(place) * count
        // The square the place is in, and those next to its nearest corner.
        val columns = listOf((x - 0.5).toInt(), (x + 0.5).toInt())
        val rows = listOf((y - 0.5).toInt(), (y + 0.5).toInt())
        rows.flatMap { row -> columns.map { TileId(DEEPEST, Math.floorMod(it, count), row) } }
            .map { id ->
                async {
                    tile(id)?.mosques.orEmpty().map { Mosque(it.name, Mercator.place((id.x + it.x.toDouble()) / count, (id.y + it.y.toDouble()) / count)) }
                }
            }
            .awaitAll().flatten()
    }

    private suspend fun load(id: TileId): Drawing? = line.withPermit {
        val file = File(folder, "${id.zoom}-${id.x}-${id.y}")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < 60 * DAY_MS
        if (fresh) read(file.readBytes())?.let { return@withPermit it }
        val bytes = address()?.let { download(it.replace("{z}", "${id.zoom}").replace("{x}", "${id.x}").replace("{y}", "${id.y}")) }
        val drawing = bytes?.let(::read)
        when {
            drawing != null -> {
                keep(file, bytes)
                drawing
            }
            // An old map is better than none.
            file.exists() -> read(file.readBytes())
            else -> null
        }
    }

    /** The address changes every week with the map. It is asked for once each time the app runs. */
    private suspend fun address(): String? = addressLock.withLock {
        address ?: try {
            download(INDEX)?.let { JSONObject(String(it)).getJSONArray("tiles").getString(0) }?.takeIf { it.startsWith("https://") }
                ?.also { address = it }
        } catch (_: JSONException) {
            null
        }
    }

    private fun read(bytes: ByteArray): Drawing? = try {
        Drawing.from(bytes)
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun keep(file: File, bytes: ByteArray) {
        try {
            folder.mkdirs()
            val new = File(folder, "${file.name}.new")
            new.writeBytes(bytes)
            new.renameTo(file)
            val all = folder.listFiles().orEmpty()
            var size = all.sumOf { it.length() }
            if (size > ROOM) for (old in all.sortedBy { it.lastModified() }) {
                size -= old.length()
                old.delete()
                if (size < ROOM * 3 / 4) break
            }
        } catch (_: IOException) {
            // The phone is full. The map still shows, it is just not kept.
        }
    }

    /** One square of the map as shapes, with sides of [SIDE], in the order they are painted. */
    class Drawing(val shapes: List<Shape>, val names: List<Name>, val mosques: List<PointOnTile>) {
        class Shape(val style: Style, val path: android.graphics.Path)
        /** Where a name or a point stands, from 0 to 1 over the square. */
        class Name(val text: String, val x: Float, val y: Float, val rank: Int)
        class PointOnTile(val name: String, val x: Float, val y: Float)

        companion object {
            const val SIDE = 4096f
            private val LAYERS = setOf("landcover", "landuse", "park", "water", "building", "transportation", "place", "poi")

            fun from(bytes: ByteArray): Drawing {
                val paths = java.util.EnumMap<Style, android.graphics.Path>(Style::class.java)
                val names = ArrayList<Name>()
                val mosques = ArrayList<PointOnTile>()
                VectorTile.read(bytes, LAYERS) { feature ->
                    if (feature.kind == VectorTile.Kind.POINT) {
                        val name = feature.text("name:ar") ?: feature.text("name").orEmpty()
                        val at = FirstPoint().also(feature::draw)
                        when {
                            feature.layer == "place" && name.isNotEmpty() -> names += Name(name, at.x, at.y, (feature["rank"] as? Long)?.toInt() ?: 99)
                            feature.layer == "poi" && feature.text("class") == "place_of_worship" && feature.text("subclass") == "muslim" ->
                                mosques += PointOnTile(name, at.x, at.y)
                        }
                        return@read
                    }
                    val style = style(feature) ?: return@read
                    val path = paths.getOrPut(style) {
                        android.graphics.Path().apply { if (feature.kind == VectorTile.Kind.AREA) fillType = android.graphics.Path.FillType.EVEN_ODD }
                    }
                    feature.draw(object : VectorTile.Pen {
                        override fun move(x: Float, y: Float) = path.moveTo(x * SIDE, y * SIDE)
                        override fun line(x: Float, y: Float) = path.lineTo(x * SIDE, y * SIDE)
                        override fun close() = path.close()
                    })
                }
                return Drawing(paths.map { (style, path) -> Shape(style, path) }, names.sortedBy { it.rank }, mosques)
            }

            private fun style(feature: VectorTile.Feature): Style? = when (feature.layer) {
                "water" -> Style.WATER
                "park" -> Style.GREEN
                "landcover" -> if (feature.text("class") in setOf("grass", "wood", "farmland")) Style.GREEN else null
                "landuse" -> if (feature.text("class") in setOf("cemetery", "pitch", "playground")) Style.GREEN else null
                "building" -> Style.BUILDING
                "transportation" -> if (feature.kind != VectorTile.Kind.LINE) null else when (feature.text("class")) {
                    "motorway", "trunk" -> Style.HIGHWAY
                    "primary" -> Style.PRIMARY
                    "secondary", "tertiary" -> Style.SECONDARY
                    "minor" -> Style.STREET
                    "service", "path", "track" -> Style.PATH
                    else -> null
                }
                else -> null
            }
        }
    }

    private class FirstPoint : VectorTile.Pen {
        var x = 0f
        var y = 0f
        private var done = false

        override fun move(x: Float, y: Float) {
            if (done) return
            done = true
            this.x = x
            this.y = y
        }

        override fun line(x: Float, y: Float) = Unit
        override fun close() = Unit
    }

    /** In the order they are painted. [width] is that of a street in metres, or 0 for an area. */
    enum class Style(val width: Float) { GREEN(0f), WATER(0f), BUILDING(0f), PATH(3f), STREET(9f), SECONDARY(13f), PRIMARY(17f), HIGHWAY(20f) }

    companion object {
        /** Squares closer than this are not made, the last ones are drawn larger. */
        const val DEEPEST = 14
        private const val INDEX = "https://tiles.openfreemap.org/planet"
        private const val ROOM = 40L * 1024 * 1024
        private const val LARGEST = 8 * 1024 * 1024

        @Volatile
        internal var shared: StreetMap? = null

        fun get(context: Context): StreetMap = shared ?: synchronized(this) {
            shared ?: StreetMap(File(context.applicationContext.cacheDir, "streets"), ::fetch).also { shared = it }
        }

        private fun fetch(address: String): ByteArray? {
            val connection = try {
                URL(address).openConnection() as HttpURLConnection
            } catch (_: IOException) {
                return null
            }
            return try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 15_000
                connection.setRequestProperty("User-Agent", "ZadAlMuslim/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.APPLICATION_ID})")
                when (connection.responseCode) {
                    200 -> connection.inputStream.use { it.readBytes() }.takeIf { it.size <= LARGEST }
                    // An empty square of the sea.
                    204 -> ByteArray(0)
                    else -> null
                }
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                // Some phones let their owner take the network away from an app.
                null
            } finally {
                connection.disconnect()
            }
        }
    }
}
