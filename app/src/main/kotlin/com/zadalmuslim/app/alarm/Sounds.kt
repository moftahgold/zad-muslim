package com.zadalmuslim.app.alarm

import android.content.Context
import android.media.MediaPlayer
import androidx.annotation.RawRes
import com.zadalmuslim.app.R
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Prayer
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
        Builtin("adhan_nafees", "أحمد النفيس", "3:22", R.raw.adhan_nafees, FAJR),
        Builtin("adhan_alafasy_1", "مشاري العفاسي", "3:33", R.raw.adhan_alafasy_1, FAJR),
        Builtin("adhan_alafasy_2", "مشاري العفاسي، تسجيل ثانٍ", "3:56", R.raw.adhan_alafasy_2, FAJR),
        Builtin("adhan_alafasy_3", "مشاري العفاسي، تسجيل ثالث", "4:12", R.raw.adhan_alafasy_3, FAJR),
        Builtin("adhan_zahrani", "منصور الزهراني", "2:11", R.raw.adhan_zahrani, FAJR),
        Builtin("adhan_ozcan", "مصطفى أوزجان", "3:51", R.raw.adhan_ozcan, FAJR),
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
        if (sound.isOwn) null else (adhans + fajrAdhans + tones).find { it.id == sound.id } ?: adhans.first()

    /** What sounds at [prayer]. Until the user picks one for Fajr, an adhan of the app gives way to its Fajr adhan. */
    fun at(prayer: Prayer?, settings: Settings): AdhanSound {
        if (prayer != Prayer.FAJR) return settings.sound
        return settings.fajrSound ?: find(settings.sound)?.fajr?.let { AdhanSound(it) } ?: settings.sound
    }

    /**
     * [settings] with [sound] for Fajr or for the other prayers. A recording for the others lacks the words of Fajr,
     * so Fajr gets an adhan of its own with the first of them, and the user can still let it follow.
     */
    fun choose(settings: Settings, sound: AdhanSound, fajr: Boolean): Settings = when {
        fajr -> settings.copy(fajrSound = sound)
        sound.isOwn && !settings.sound.isOwn && settings.fajrSound == null -> settings.copy(sound = sound, fajrSound = AdhanSound(FAJR))
        else -> settings.copy(sound = sound)
    }

    fun name(sound: AdhanSound): String = find(sound)?.name ?: sound.customName

    /** Opens what sounds at [prayer], or an adhan of the app if the recording of the user is gone or broken. */
    fun open(context: Context, prayer: Prayer?, settings: Settings, player: MediaPlayer) =
        open(context, at(prayer, settings), prayer == Prayer.FAJR, player)

    fun open(context: Context, sound: AdhanSound, fajr: Boolean, player: MediaPlayer) {
        if (context.zad.recordings.has(sound)) {
            try {
                context.zad.recordings.file(sound.id).inputStream().use { player.setDataSource(it.fd) }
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
