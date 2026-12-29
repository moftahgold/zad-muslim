package com.zadalmuslim.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.zadalmuslim.app.BuildConfig
import com.zadalmuslim.app.alarm.MushafJob
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.BitSet
import java.util.Locale
import java.util.zip.CRC32
import java.util.zip.InflaterInputStream

/** Why a page is not there. */
enum class Trouble { OFFLINE, UNREACHABLE, FULL }

/** What a phone has of one riwayah, and what it is still getting. */
class Shelf(private val pages: BitSet, val wanted: Set<Int> = emptySet(), val trouble: Trouble? = null) {
    val count: Int get() = pages.cardinality()
    val isWhole: Boolean get() = count == Surahs.PAGES

    fun has(page: Int): Boolean = pages[page]

    fun countOf(some: IntRange): Int = some.count { pages[it] }

    internal fun with(page: Int, there: Boolean) = Shelf((pages.clone() as BitSet).apply { set(page, there) }, wanted, trouble)

    internal fun wanting(juz: Set<Int>) = Shelf(pages, juz, null)

    internal fun after(trouble: Trouble?) = Shelf(pages, wanted, trouble)
}

/**
 * The pages of one riwayah. A page is fetched when it is opened for the first time, and then stays on the
 * phone. A juz or the whole mushaf can be fetched ahead. That goes on where it stopped, page by page, after
 * a lost connection and after the app was closed.
 *
 * At the source each juz is one file with its pages one after the other. The app knows the size and the
 * checksum of every page, so it asks for just the bytes of the pages it needs, and never keeps a broken one.
 * tools/split_mushaf.py makes these files.
 */
class MushafPages internal constructor(
    private val name: String,
    private val folder: File,
    private val asset: (String) -> InputStream,
    private val sources: List<String>,
    private val memory: Memory,
    private val pause: Long = 2_000,
) {
    /** Keeps which juz are wanted while the app is closed. */
    interface Memory {
        var wanted: Set<Int>

        /** Called when there is something to fetch, so that it also goes on without the app. */
        fun goOnLater()
    }

    private val table = Table(asset("mushaf/$name.bin").use { it.readBytes() })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var worker: Job? = null

    /** The source that answered last, as an index of [sources]. */
    @Volatile
    private var best = 0

    private val state = MutableStateFlow(Shelf(there(), memory.wanted))
    val shelf: StateFlow<Shelf> get() = state

    init {
        // Pages that were being written when the phone went off.
        folder.listFiles { file -> pageOf(file) == null }?.forEach { it.delete() }
    }

    /** Whether the pages know which letters take the colours of tajweed. */
    val hasTajweed: Boolean get() = table.hasTajweed

    val size: Long get() = table.size(1..Surahs.PAGES)

    fun size(juz: Int): Long = table.size(pagesOf(juz))

    /** Fetches a page that is not there yet. Null when the page is there now. */
    suspend fun bring(page: Int): Trouble? {
        if (state.value.has(page)) return null
        // On its own, so that a reader who turns on does not wait for a connection that hangs.
        val work = scope.async { fetch(page..page) }
        return try {
            work.await()
        } finally {
            work.cancel()
        }
    }

    /** Null when the page is not on the phone. Reads from storage, so call it away from the main thread. */
    fun page(number: Int, tajweed: Boolean = false): MushafPage? {
        val packed = try {
            if (number <= INSIDE) inside(number) else file(number).readBytes()
        } catch (_: IOException) {
            null
        }
        if (packed == null || !table.fits(number, packed)) {
            // Lost or damaged. It is fetched again when it is opened the next time.
            file(number).delete()
            state.update { if (it.has(number)) it.with(number, false) else it }
            return null
        }
        return MushafPage.read(number, InflaterInputStream(packed.inputStream()).readBytes(), tajweed && hasTajweed)
    }

    /** Fetches these juz ahead, one after the other. */
    fun want(juz: Iterable<Int>) = want { it + juz }

    fun forget(juz: Iterable<Int>) = want { it - juz.toSet() }

    private fun want(change: (Set<Int>) -> Set<Int>) {
        synchronized(lock) {
            memory.wanted = change(memory.wanted)
            state.update { it.wanting(memory.wanted) }
        }
        goOn()
    }

    /** Goes on with what is wanted. Null when nothing is. */
    fun goOn(): Job? = synchronized(lock) {
        if (memory.wanted.isEmpty()) return null
        if (worker == null) {
            memory.goOnLater()
            state.update { it.after(null) }
            worker = scope.launch { fetchWanted() }
        }
        worker
    }

    /** Takes the pages off the phone. */
    fun clear() {
        forget(1..30)
        scope.launch {
            folder.listFiles { file -> pageOf(file) != null }?.forEach { it.delete() }
            state.update { Shelf(there(), it.wanted, it.trouble) }
        }
    }

    private suspend fun fetchWanted() {
        var tries = 0
        while (true) {
            val run = nextRun() ?: return
            val before = state.value.count
            val trouble = fetch(run) { juzOf(run.first) in state.value.wanted } ?: continue
            // A connection that breaks now and then still brings pages each time.
            tries = if (state.value.count > before) 0 else tries + 1
            if (trouble != Trouble.FULL && tries < TRIES) {
                delay(tries * pause)
                continue
            }
            synchronized(lock) {
                worker = null
                state.update { it.after(trouble) }
            }
            return
        }
    }

    /** The next pages that are missing side by side in a wanted juz. Without any the work is done. */
    private fun nextRun(): IntRange? = synchronized(lock) {
        for (juz in memory.wanted.sorted()) {
            val pages = pagesOf(juz)
            val first = pages.firstOrNull { !state.value.has(it) }
            if (first != null) return first..((first..pages.last).firstOrNull { state.value.has(it) }?.minus(1) ?: pages.last)
            memory.wanted -= juz
            state.update { it.wanting(memory.wanted) }
        }
        worker = null
        null
    }

    /** Pages of one juz that stand side by side. It stops early, without trouble, when they are not [needed] any more. */
    private suspend fun fetch(pages: IntRange, needed: () -> Boolean = { true }): Trouble? = withContext(Dispatchers.IO) {
        var trouble = Trouble.OFFLINE
        repeat(sources.size) {
            val source = (best + it) % sources.size
            val first = pages.firstOrNull { page -> !state.value.has(page) } ?: return@withContext null
            try {
                receive(sources[source], first..pages.last, needed)
                best = source
                return@withContext null
            } catch (_: FullException) {
                return@withContext Trouble.FULL
            } catch (_: AnswerException) {
                trouble = Trouble.UNREACHABLE
            } catch (_: IOException) {
                // No connection, or one that broke. When this work was called off, that is the reason.
                ensureActive()
            } catch (_: SecurityException) {
                // Some phones let their owner take the network away from an app.
            }
        }
        trouble
    }

    private suspend fun receive(source: String, pages: IntRange, needed: () -> Boolean) = coroutineScope {
        val juz = juzOf(pages.first)
        val start = table.size(pagesOf(juz).first until pages.first)
        val connection = URL("$source/$name/${"%02d".format(Locale.ROOT, juz)}.zad").openConnection() as HttpURLConnection
        // Reading waits for the network and does not notice that nobody needs the page any more.
        val end = launch(Dispatchers.IO) {
            try {
                awaitCancellation()
            } finally {
                connection.disconnect()
            }
        }
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", "ZadAlMuslim/${BuildConfig.VERSION_NAME} (Android; ${BuildConfig.APPLICATION_ID})")
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("Range", "bytes=$start-${start + table.size(pages) - 1}")
            val from = when (connection.responseCode) {
                206 -> pages.first.also { if (connection.getHeaderField("Content-Range")?.startsWith("bytes $start-") != true) throw AnswerException() }
                // A source that sends the whole juz is good too. The page of a hotel that asks for a password is not.
                200 -> pagesOf(juz).first.also { if (connection.getHeaderField("Content-Length")?.toLongOrNull()?.equals(size(juz)) == false) throw AnswerException() }
                else -> throw AnswerException()
            }
            val stream = DataInputStream(connection.inputStream.buffered())
            for (page in from..pages.last) {
                ensureActive()
                if (!needed()) break
                val packed = ByteArray(table.size(page..page).toInt())
                stream.readFully(packed)
                if (!table.fits(page, packed)) throw AnswerException()
                if (!state.value.has(page)) keep(page, packed)
            }
        } finally {
            end.cancel()
        }
    }

    private fun keep(page: Int, packed: ByteArray) {
        var new: File? = null
        try {
            folder.mkdirs()
            // The same page can come twice at once, for the reader and with its juz.
            new = File.createTempFile("page-$page-", ".new", folder)
            new.writeBytes(packed)
            if (!new.renameTo(file(page))) throw IOException()
        } catch (_: IOException) {
            new?.delete()
            throw FullException()
        }
        state.update { it.with(page, true) }
    }

    private fun file(page: Int) = File(folder, "$page.zad")

    private fun inside(page: Int): ByteArray = DataInputStream(asset("mushaf/$name.zad")).use { stream ->
        stream.readFully(ByteArray(table.size(1 until page).toInt()))
        ByteArray(table.size(page..page).toInt()).also(stream::readFully)
    }

    private fun pageOf(file: File): Int? = file.name.removeSuffix(".zad").toIntOrNull()

    private fun there() = BitSet(Surahs.PAGES + 1).apply {
        set(1, INSIDE + 1)
        folder.listFiles().orEmpty().mapNotNull(::pageOf).forEach { set(it) }
    }

    /** The size and the checksum of each page. */
    private class Table(bytes: ByteArray) {
        private val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val hasTajweed = data.get(0) == 1.toByte()

        fun size(pages: IntRange): Long = pages.sumOf { data.getInt(place(it)).toLong() }

        fun fits(page: Int, packed: ByteArray): Boolean =
            packed.size == data.getInt(place(page)) && CRC32().apply { update(packed) }.value.toInt() == data.getInt(place(page) + 4)

        private fun place(page: Int) = 3 + (page - 1) * 8
    }

    /** The source answered, but not with the pages. */
    private class AnswerException : IOException()

    private class FullException : IOException()

    companion object {
        /** The first pages come with the app, so that it never opens on an empty page. */
        const val INSIDE = 3
        private const val TRIES = 3

        /** Goes up when the pages are made anew. The old ones are then left where they are for older versions of the app. */
        private const val EDITION = "v1"
        private val SOURCES = listOf(
            "https://cdn.jsdelivr.net/gh/moftahgold/zad-mushaf@$EDITION",
            "https://raw.githubusercontent.com/moftahgold/zad-mushaf/$EDITION",
        )
        private val open = HashMap<Boolean, MushafPages>()

        fun juzOf(page: Int): Int = Surahs.juz(page)

        fun pagesOf(juz: Int): IntRange = Surahs.juzPage[juz - 1]..(Surahs.juzPage.getOrNull(juz)?.minus(1) ?: Surahs.PAGES)

        @Synchronized
        fun get(context: Context, qalun: Boolean): MushafPages = open.getOrPut(qalun) {
            val app = context.applicationContext
            val name = if (qalun) "qalun" else "hafs"
            // Up to 65 MB, which must not fill the room that a phone has for backups.
            MushafPages(name, File(app.noBackupFilesDir, "mushaf-$EDITION/$name"), app.assets::open, SOURCES, Notes(app, name))
        }

        @Synchronized
        internal fun use(qalun: Boolean, pages: MushafPages?) {
            if (pages == null) open.remove(qalun) else open[qalun] = pages
        }

        private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("mushaf", Context.MODE_PRIVATE)

        /** Whether the choice between the whole mushaf and page by page was shown. */
        fun wasAsked(context: Context): Boolean = prefs(context).getBoolean("asked", false)

        fun setAsked(context: Context) = prefs(context).edit().putBoolean("asked", true).apply()

        /** Emits when there is a connection, and again each time it comes back. */
        fun connections(context: Context): Flow<Unit> = callbackFlow {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    trySend(Unit)
                }
            }
            val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
            manager.registerNetworkCallback(request, callback)
            awaitClose { manager.unregisterNetworkCallback(callback) }
        }
    }

    private class Notes(private val context: Context, private val name: String) : Memory {
        override var wanted: Set<Int>
            get() = prefs(context).getStringSet(name, null).orEmpty().mapTo(HashSet()) { it.toInt() }
            set(value) = prefs(context).edit().putStringSet(name, value.mapTo(HashSet()) { "$it" }).apply()

        override fun goOnLater() = MushafJob.schedule(context)
    }
}
