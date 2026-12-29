package com.zadalmuslim.app.data

import android.content.Context
import android.net.Uri
import com.zadalmuslim.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * One famous muezzin. The recordings belong to their owners, so none of them is in the app until the owner
 * agrees: [page] is where the user can hear the adhan and get it for their own use, with the button named
 * [button] on the [site]. One whose owner has agreed moves to [com.zadalmuslim.app.alarm.Sounds].
 */
data class Muezzin(
    val id: String,
    val name: String,
    val about: String,
    val fajr: Boolean,
    val page: String,
    val site: String,
    val button: String,
)

data class MuezzinGroup(val title: String, val muezzins: List<Muezzin>)

/** [note] says whose the recordings are and where the pages come from. */
class MuezzinList(val version: Int, val note: String, val groups: List<MuezzinGroup>)

/**
 * The list comes with the app. A newer one is fetched now and then, because the pages can move or close
 * while the app on the phone stays the same.
 */
object Muezzins {
    private const val LARGEST = 200_000
    private const val DAY = 24 * 3600_000L

    fun load(context: Context): MuezzinList {
        val own = parse(context.assets.open("muezzins.json").use { it.readBytes().decodeToString() })
        val newer = try {
            parse(file(context).readText())
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        }
        return newer?.takeIf { it.version > own.version } ?: own
    }

    /** Null when there is nothing newer. */
    suspend fun refresh(context: Context, address: String = BuildConfig.MUEZZINS_LIST): MuezzinList? = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences("muezzins", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("asked", 0) in 0 until DAY) return@withContext null
        try {
            val connection = Web.open(address) { context.assets.open("roots.pem") }
            val text = Web.using(connection) {
                if (connection.responseCode != 200 || connection.contentLength > LARGEST) throw IOException()
                connection.inputStream.use(::read).decodeToString()
            }
            prefs.edit().putLong("asked", now).apply()
            val list = parse(text)
            if (list.version <= load(context).version) return@withContext null
            file(context).writeText(text)
            list
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            null
        } catch (_: JSONException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private fun read(stream: InputStream): ByteArray {
        val all = ByteArrayOutputStream()
        val part = ByteArray(8192)
        while (true) {
            val n = stream.read(part)
            if (n < 0) return all.toByteArray()
            all.write(part, 0, n)
            if (all.size() > LARGEST) throw IOException("too large")
        }
    }

    private fun file(context: Context) = File(context.applicationContext.noBackupFilesDir, "muezzins.json")

    /** Throws a [JSONException] for a list that cannot be shown in full. */
    internal fun parse(text: String): MuezzinList {
        val all = JSONObject(text)
        val json = all.getJSONArray("groups")
        val groups = List(json.length()) { json.getJSONObject(it) }.map { group ->
            val items = group.getJSONArray("i")
            MuezzinGroup(group.getString("t"), List(items.length()) { muezzin(items.getJSONObject(it), all) })
        }
        val ids = groups.flatMap { it.muezzins }.map { it.id }
        if (ids.isEmpty() || groups.any { it.muezzins.isEmpty() }) throw JSONException("empty")
        // The screen tells them apart by these.
        if (ids.toSet().size < ids.size || groups.map { it.title }.toSet().size < groups.size) throw JSONException("twice")
        return MuezzinList(all.getInt("v"), all.getString("note"), groups)
    }

    private fun muezzin(item: JSONObject, all: JSONObject): Muezzin {
        val page = item.getString("p")
        if (Uri.parse(page).host.isNullOrEmpty() || !page.startsWith("https://") && !BuildConfig.DEBUG) throw JSONException("no page")
        return Muezzin(
            item.getString("id"), item.getString("n"), item.getString("a"), item.optInt("r") == 1, page,
            item.optString("site").ifEmpty { all.getString("site") }, item.optString("button").ifEmpty { all.getString("button") },
        )
    }
}
