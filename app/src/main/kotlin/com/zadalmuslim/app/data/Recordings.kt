package com.zadalmuslim.app.data

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream

/** An adhan the user added: from the phone, or from the list of famous muezzins. */
data class Recording(
    /** Begins with [AdhanSound.OWN]. */
    val id: String,
    val name: String,
    /** The adhan of Fajr, which has words of its own. */
    val fajr: Boolean,
    /** Which entry of [Muezzins] it is, so that the list can show that it is here. */
    val muezzin: String = "",
    /** Whom to thank, when the owner asked for it. */
    val credit: String = "",
    val length: Int = 0,
)

/**
 * The recordings of the user, copied into the app, so that they play with no connection and even if
 * the original is moved or deleted. They are kept where they can be read before the first unlock
 * after a restart.
 */
class Recordings(context: Context) {
    private val folder = File(context.deviceProtected().filesDir, "adhan")
    private val index = File(folder, "list.json")
    private val state = MutableStateFlow(read())

    val flow: StateFlow<List<Recording>> get() = state

    fun file(id: String) = File(folder, id.removePrefix(AdhanSound.OWN))

    fun has(sound: AdhanSound): Boolean = sound.isOwn && file(sound.id).length() > 0

    /** The one recording for all prayers and the one for Fajr that older versions had, with the names the settings know. */
    fun takeOver(settings: Settings) {
        for ((id, sound, fajr) in listOf(Triple(AdhanSound.OLD_OWN, settings.sound, false), Triple(AdhanSound.OLD_OWN_FAJR, settings.fajrSound, true))) {
            if (file(id).length() == 0L || state.value.any { it.id == id }) continue
            keep(state.value + Recording(id, sound?.takeIf { it.id == id }?.customName?.ifEmpty { null } ?: "تسجيل من هاتفك", fajr))
        }
    }

    /** Copies [source] into the app. A file that cannot be played is refused now, not at dawn. */
    @Synchronized
    @Throws(IOException::class)
    fun add(source: InputStream, name: String, fajr: Boolean, muezzin: String = "", credit: String = ""): Recording {
        folder.mkdirs()
        val fresh = File(folder, "new")
        try {
            fresh.outputStream().use { to ->
                val buffer = ByteArray(32_768)
                var size = 0L
                while (true) {
                    val n = source.read(buffer)
                    if (n < 0) break
                    size += n
                    if (size > LARGEST) throw IOException("too large")
                    to.write(buffer, 0, n)
                }
            }
            val length = lengthOf(fresh)
            // A famous muezzin is in the list once, so a second try takes the place of the first.
            val old = state.value.find { muezzin.isNotEmpty() && it.muezzin == muezzin }
            val id = old?.id ?: (AdhanSound.OWN + System.currentTimeMillis().toString(36))
            if (!fresh.renameTo(file(id))) throw IOException("cannot keep")
            val recording = Recording(id, name.trim().take(NAME_LENGTH).ifEmpty { "تسجيل من هاتفك" }, fajr, muezzin, credit, length)
            keep(if (old == null) state.value + recording else state.value.map { if (it.id == id) recording else it })
            return recording
        } finally {
            fresh.delete()
        }
    }

    @Throws(IOException::class)
    fun add(context: Context, source: Uri, name: String, fajr: Boolean, muezzin: String = ""): Recording {
        val input = try {
            context.contentResolver.openInputStream(source)
        } catch (e: SecurityException) {
            throw IOException("not allowed", e)
        } ?: throw IOException("cannot open")
        return input.use { add(it, name, fajr, muezzin) }
    }

    @Synchronized
    fun change(recording: Recording) = keep(state.value.map { if (it.id == recording.id) recording else it })

    @Synchronized
    fun remove(id: String) {
        keep(state.value.filter { it.id != id })
        file(id).delete()
    }

    @Synchronized
    fun wipe() {
        folder.deleteRecursively()
        state.value = emptyList()
    }

    private fun lengthOf(file: File): Int {
        val player = MediaPlayer()
        try {
            file.inputStream().use { player.setDataSource(it.fd) }
            player.prepare()
            if (player.duration < 1000) throw IOException("too short")
            return player.duration
        } catch (e: RuntimeException) {
            throw IOException("cannot play", e)
        } finally {
            player.release()
        }
    }

    private fun keep(list: List<Recording>) {
        folder.mkdirs()
        val out = JSONArray()
        for (r in list) {
            out.put(
                JSONObject().put("id", r.id).put("name", r.name).put("fajr", r.fajr)
                    .put("muezzin", r.muezzin).put("credit", r.credit).put("length", r.length),
            )
        }
        val fresh = File(folder, "list.new")
        try {
            fresh.writeText(out.toString())
            fresh.renameTo(index)
        } catch (_: IOException) {
            // The storage is full. The list is still right until the app closes.
        }
        state.value = list
    }

    private fun read(): List<Recording> = try {
        val list = JSONArray(index.readText())
        List(list.length()) { list.getJSONObject(it) }.map {
            Recording(
                it.getString("id"), it.getString("name"), it.optBoolean("fajr"),
                it.optString("muezzin"), it.optString("credit"), it.optInt("length"),
            )
        }.filter { file(it.id).length() > 0 }
    } catch (_: IOException) {
        emptyList()
    } catch (_: JSONException) {
        emptyList()
    }

    companion object {
        const val NAME_LENGTH = 60
        private const val LARGEST = 40_000_000L
    }
}
