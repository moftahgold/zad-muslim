package com.zadalmuslim.app.data

import android.content.Context
import com.zadalmuslim.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * One famous muezzin. Their recordings belong to them, so each has a [page] where the user can hear and get
 * the adhan for their own use. Once the owner has given permission, the entry gets a [file], and the app
 * brings it by itself.
 */
data class Muezzin(
    val id: String,
    val name: String,
    val about: String,
    val fajr: Boolean = false,
    val page: String = "",
    val file: String = "",
    val size: Long = 0,
    val sha256: String = "",
    val credit: String = "",
)

data class MuezzinGroup(val title: String, val muezzins: List<Muezzin>)

/** The list that comes with the app, and the newer one from the internet once it was fetched. */
object Muezzins {
    private const val LARGEST_LIST = 400_000
    private const val LARGEST_FILE = 25_000_000L

    fun load(context: Context): List<MuezzinGroup> {
        val own = parse(context.assets.open("muezzins.json").use { String(it.readBytes()) }).orEmpty()
        val newer = try {
            parse(kept(context).readText())
        } catch (_: IOException) {
            null
        }
        return if (newer == null) own else merge(own, newer)
    }

    /** Asks for the newer list. Null when there is none, or no connection. */
    suspend fun refresh(context: Context): List<MuezzinGroup>? = withContext(Dispatchers.IO) {
        if (BuildConfig.MUEZZINS.isEmpty()) return@withContext null
        try {
            val text = get(BuildConfig.MUEZZINS) { String(it.inputStream.readAtMost(LARGEST_LIST)) }
            val newer = parse(text) ?: return@withContext null
            kept(context).writeText(text)
            merge(load(context), newer)
        } catch (_: IOException) {
            null
        }
    }

    /** Brings the recording of [muezzin] and keeps it with those of the user. */
    @Throws(IOException::class)
    suspend fun download(context: Context, muezzin: Muezzin, to: Recordings, onPart: (Float) -> Unit): Recording = withContext(Dispatchers.IO) {
        val job = coroutineContext
        val part = File(context.cacheDir, "muezzin")
        try {
            get(muezzin.file) { connection ->
                val whole = connection.contentLength.toLong().takeIf { it > 0 } ?: muezzin.size
                val digest = MessageDigest.getInstance("SHA-256")
                var size = 0L
                part.outputStream().use { out ->
                    val buffer = ByteArray(32_768)
                    while (true) {
                        job.ensureActive()
                        val n = connection.inputStream.read(buffer)
                        if (n < 0) break
                        size += n
                        if (size > LARGEST_FILE) throw IOException("too large")
                        digest.update(buffer, 0, n)
                        out.write(buffer, 0, n)
                        if (whole > 0) onPart((size / whole.toFloat()).coerceAtMost(1f))
                    }
                }
                val found = digest.digest().joinToString("") { "%02x".format(it) }
                if (muezzin.sha256.isNotEmpty() && !found.equals(muezzin.sha256, ignoreCase = true)) throw IOException("not the file it should be")
            }
            part.inputStream().use { to.add(it, muezzin.name, muezzin.fajr, muezzin.id, muezzin.credit) }
        } finally {
            part.delete()
        }
    }

    /** An entry of the newer list takes the place of the one with the same name in the app, and a new one joins its group. */
    internal fun merge(own: List<MuezzinGroup>, newer: List<MuezzinGroup>): List<MuezzinGroup> {
        val fresh = newer.flatMap { it.muezzins }.associateBy { it.id }
        val known = own.flatMap { it.muezzins }.map { it.id }.toSet()
        val groups = own.map { group ->
            val added = newer.filter { it.title == group.title }.flatMap { it.muezzins }.filter { it.id !in known }
            MuezzinGroup(group.title, group.muezzins.map { fresh[it.id] ?: it } + added)
        }
        val titles = own.map { it.title }
        val more = newer.filter { it.title !in titles }.map { g -> MuezzinGroup(g.title, g.muezzins.filter { it.id !in known }) }.filter { it.muezzins.isNotEmpty() }
        return groups + more
    }

    /** Null for a text that is no list. An entry that leads nowhere, or to anything but https, is left out. */
    internal fun parse(text: String): List<MuezzinGroup>? = try {
        val groups = JSONObject(text).getJSONArray("groups")
        List(groups.length()) { groups.getJSONObject(it) }.map { group ->
            val items = group.getJSONArray("i")
            MuezzinGroup(
                group.getString("t"),
                List(items.length()) { items.getJSONObject(it) }.map {
                    Muezzin(
                        it.getString("id"), it.getString("n"), it.optString("a"), it.optInt("r") == 1,
                        it.optString("p").secure(), it.optString("f").secure(), it.optLong("b"), it.optString("h"), it.optString("c"),
                    )
                }.filter { it.page.isNotEmpty() || it.file.isNotEmpty() },
            )
        }
    } catch (_: JSONException) {
        null
    }

    private fun String.secure() = takeIf { it.startsWith("https://") }.orEmpty()

    private fun kept(context: Context) = File(context.filesDir, "muezzins.json")

    private fun <T> get(address: String, read: (HttpURLConnection) -> T): T {
        val connection = URL(address).openConnection() as? HttpURLConnection ?: throw IOException("no address")
        connection.connectTimeout = 10_000
        connection.readTimeout = 20_000
        connection.setRequestProperty("User-Agent", "ZadAlMuslim/${BuildConfig.VERSION_NAME}")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("answer ${connection.responseCode}")
            return read(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun java.io.InputStream.readAtMost(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > limit) throw IOException("too large")
        }
    }
}
