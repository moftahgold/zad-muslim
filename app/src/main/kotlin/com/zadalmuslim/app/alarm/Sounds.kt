package com.zadalmuslim.app.alarm

import android.content.Context
import android.media.MediaPlayer
import android.net.Uri
import androidx.annotation.RawRes
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.deviceProtected
import com.zadalmuslim.core.Prayer
import java.io.File
import java.io.IOException

/** What can sound at prayer time: what comes with the app, and the recordings the user adds. */
object Sounds {
    /**
     * [fajr] is the recording that takes its place at Fajr, whose adhan has words of its own.
     * It is null for a tone, which suits every prayer, and for a Fajr adhan, which suits only Fajr.
     */
    class Builtin(val id: String, val name: String, val about: String, @param:RawRes val file: Int, val fajr: String? = null)

    private const val FAJR = "fajr_khalaf"

    private val adhans = listOf(
        Builtin("adhan_khalaf", "أحمد خلف", "أداء هادئ، 2:21", R.raw.adhan_khalaf, FAJR),
        Builtin("adhan_khalaf_2", "أحمد خلف، تسجيل ثانٍ", "أداء أقصر، 1:27", R.raw.adhan_khalaf_2, FAJR),
        Builtin("adhan_azeez", "عاقب عزيز", "1:25", R.raw.adhan_azeez, FAJR),
    )
    private val fajrAdhans = listOf(
        Builtin(FAJR, "أحمد خلف، أذان الفجر", "فيه «الصلاة خير من النوم»، 1:39", R.raw.fajr_khalaf),
    )
    private val tones = listOf(
        Builtin("tone_soft", "نغمة هادئة", "نغمات متباعدة تعلو بلطف", R.raw.tone_calm),
        Builtin("tone_clear", "نغمة واضحة", "نغمة أعلى لمن يبتعد عن هاتفه", R.raw.tone_clear),
    )

    /** What the user can choose for Fajr, or for the other prayers. */
    fun builtin(fajr: Boolean): List<Builtin> = (if (fajr) fajrAdhans else adhans) + tones

    /** The sound that comes with the app, or null for a recording of the user. */
    fun find(sound: AdhanSound): Builtin? =
        if (sound.id == AdhanSound.CUSTOM) null else (adhans + fajrAdhans + tones).find { it.id == sound.id } ?: adhans.first()

    /** What sounds at [prayer]. Until the user picks one for Fajr, an adhan of the app gives way to its Fajr adhan. */
    fun at(prayer: Prayer?, settings: Settings): AdhanSound {
        if (prayer != Prayer.FAJR) return settings.sound
        return settings.fajrSound ?: find(settings.sound)?.fajr?.let { AdhanSound(it) } ?: settings.sound
    }

    fun name(sound: AdhanSound): String = find(sound)?.name ?: sound.customName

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

    /** Opens what sounds at [prayer], or an adhan of the app if the recording of the user is gone or broken. */
    fun open(context: Context, prayer: Prayer?, settings: Settings, player: MediaPlayer) =
        open(context, at(prayer, settings), prayer == Prayer.FAJR, prayer == Prayer.FAJR && settings.fajrSound != null, player)

    /** [ownFajr] says which of the two recordings of the user is meant. */
    fun open(context: Context, sound: AdhanSound, fajr: Boolean, ownFajr: Boolean, player: MediaPlayer) {
        val file = customFile(context, ownFajr)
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
        val id = (find(sound) ?: builtin(fajr).first()).file
        context.resources.openRawResourceFd(id).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        player.prepare()
    }
}
