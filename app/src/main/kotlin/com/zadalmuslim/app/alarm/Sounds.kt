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

/**
 * What sounds at prayer time: the adhans of a few well known muezzins. Whoever is chosen calls every prayer,
 * and at Fajr with his own Fajr adhan, which has «الصلاة خير من النوم».
 */
object Sounds {
    /** [fajr] is the Fajr adhan of the same muezzin, or null until the app has one; then [FALLBACK_FAJR] stands in. */
    class Builtin(val id: String, val name: String, val about: String, @param:RawRes val file: Int, @param:RawRes val fajr: Int? = null)

    /** The only Fajr adhan the app has for now, until each muezzin has his own. */
    private const val FALLBACK_FAJR = "fajr_khalaf"

    /** In the order the user asked for. Abdul Basit, Makkah and Madinah join once the app has their recordings. */
    private val adhans = listOf(
        Builtin("adhan_zahrani", "منصور الزهراني", "2:11", R.raw.adhan_zahrani),
        Builtin("adhan_alafasy_1", "مشاري العفاسي", "3:33", R.raw.adhan_alafasy_1),
        Builtin("adhan_nafees", "أحمد النفيس", "3:22", R.raw.adhan_nafees),
    )
    private val fallbackFajr = Builtin(FALLBACK_FAJR, "أذان الفجر", "فيه «الصلاة خير من النوم»", R.raw.fajr_khalaf)

    /** The muezzins the user can choose from. [fajr] is kept for the callers of older versions, and gives the same list. */
    @Suppress("UNUSED_PARAMETER")
    fun builtin(fajr: Boolean = false): List<Builtin> = adhans

    /** The muezzin that [sound] names, or the first one for anything the app no longer offers. */
    fun muezzin(sound: AdhanSound): Builtin = adhans.find { it.id == sound.id } ?: adhans.first()

    /** Whether the muezzin of [sound] has a Fajr adhan of his own yet. */
    fun hasOwnFajr(sound: AdhanSound): Boolean = muezzin(sound).fajr != null

    fun find(sound: AdhanSound): Builtin? = when (sound.id) {
        FALLBACK_FAJR -> fallbackFajr
        else -> adhans.find { it.id == sound.id } ?: adhans.first()
    }

    /** What sounds at [prayer]: the chosen muezzin, and at Fajr his Fajr adhan. */
    fun at(prayer: Prayer?, settings: Settings): AdhanSound {
        val muezzin = muezzin(settings.sound)
        if (prayer != Prayer.FAJR) return AdhanSound(muezzin.id)
        return AdhanSound(if (muezzin.fajr != null) "${muezzin.id}$FAJR_SUFFIX" else FALLBACK_FAJR)
    }

    /** [settings] with [sound] for every prayer. There is no longer a separate choice for Fajr. */
    @Suppress("UNUSED_PARAMETER")
    fun choose(settings: Settings, sound: AdhanSound, fajr: Boolean = false): Settings =
        settings.copy(sound = AdhanSound(muezzin(sound).id), fajrSound = null)

    private const val FAJR_SUFFIX = "_fajr"

    fun name(sound: AdhanSound): String =
        if (sound.id == FALLBACK_FAJR || sound.id.endsWith(FAJR_SUFFIX)) "أذان الفجر" else muezzin(sound).name

    /** Opens what sounds at [prayer], or an adhan of the app if the recording of the user is gone or broken. */
    fun open(context: Context, prayer: Prayer?, settings: Settings, player: MediaPlayer) =
        open(context, at(prayer, settings), prayer == Prayer.FAJR, player)

    @Suppress("UNUSED_PARAMETER")
    fun open(context: Context, sound: AdhanSound, fajr: Boolean, player: MediaPlayer) {
        val id = when {
            sound.id == FALLBACK_FAJR -> fallbackFajr.file
            sound.id.endsWith(FAJR_SUFFIX) -> adhans.find { "${it.id}$FAJR_SUFFIX" == sound.id }?.fajr ?: fallbackFajr.file
            else -> muezzin(sound).file
        }
        context.resources.openRawResourceFd(id).use { player.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        player.prepare()
    }
}
