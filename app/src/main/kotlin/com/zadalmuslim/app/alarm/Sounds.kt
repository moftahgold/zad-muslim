package com.zadalmuslim.app.alarm

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.annotation.RawRes
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.deviceProtected
import java.io.File
import java.io.IOException

/** What can sound at prayer time: what comes with the app, and the recordings the user adds. */
object Sounds {
    class Builtin(val id: String, val name: String, val about: String, @param:RawRes val file: Int)

    val builtin = listOf(
        Builtin("tone_calm", "نغمة هادئة", "نغمات متباعدة تعلو بلطف", R.raw.tone_calm),
        Builtin("tone_clear", "نغمة واضحة", "نغمة أعلى لمن يبتعد عن هاتفه", R.raw.tone_clear),
    )

    fun name(sound: AdhanSound): String =
        if (sound.id == AdhanSound.CUSTOM) sound.customName else (builtin.find { it.id == sound.id } ?: builtin.first()).name

    /** Kept where it can be read before the first unlock after a restart. */
    private fun customFile(context: Context, fajr: Boolean) =
        File(context.deviceProtected().filesDir, if (fajr) "adhan/fajr" else "adhan/all")

    /**
     * Copies a recording the user picked into the app, so that it plays with no connection and even
     * if the original is moved or deleted.
     */
    @Throws(IOException::class)
    fun addCustom(context: Context, source: Uri, fajr: Boolean) {
        val target = customFile(context, fajr)
        val fresh = File(target.parentFile, "new")
        target.parentFile?.mkdirs()
        try {
            val input = context.contentResolver.openInputStream(source) ?: throw IOException("cannot open")
            input.use { from -> fresh.outputStream().use { to -> from.copyTo(to) } }
            // A file that cannot be played must be refused now, not at dawn.
            val player = MediaPlayer()
            try {
                fresh.inputStream().use { player.setDataSource(it.fd) }
                player.prepare()
                if (player.duration < 1000) throw IOException("too short")
            } catch (e: RuntimeException) {
                throw IOException("cannot play", e)
            } finally {
                player.release()
            }
            if (!fresh.renameTo(target)) throw IOException("cannot keep")
        } finally {
            fresh.delete()
        }
    }

    fun removeCustom(context: Context) {
        customFile(context, fajr = true).delete()
        customFile(context, fajr = false).delete()
    }

    /** Opens the chosen sound, or the built in tone if the recording is gone or broken. */
    fun open(context: Context, sound: AdhanSound, fajr: Boolean, player: MediaPlayer) {
        val file = customFile(context, fajr)
        if (sound.id == AdhanSound.CUSTOM && file.length() > 0) {
            try {
                file.inputStream().use { player.setDataSource(it.fd) }
                player.prepare()
                return
            } catch (_: IOException) {
                player.reset()
            } catch (_: RuntimeException) {
                player.reset()
            }
        }
        val id = (builtin.find { it.id == sound.id } ?: builtin.first()).file
        context.resources.openRawResourceFd(id).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        player.prepare()
    }
}
