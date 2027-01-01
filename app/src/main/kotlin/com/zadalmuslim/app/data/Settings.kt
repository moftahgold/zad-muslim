package com.zadalmuslim.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import com.zadalmuslim.core.AlertSettings
import com.zadalmuslim.core.AsrRule
import com.zadalmuslim.core.CalculationSettings
import com.zadalmuslim.core.Method
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.Planner
import com.zadalmuslim.core.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.util.TimeZone

enum class Night { SYSTEM, LIGHT, DARK }

/** Where the times are for. [place] can be a little way from the named city. */
data class Home(val city: String, val country: String, val place: Place, val zoneId: String) {
    val zone: TimeZone get() = TimeZone.getTimeZone(zoneId)
}

/** What sounds at prayer time: something that comes with the app, or a recording the user added. */
data class AdhanSound(val id: String = DEFAULT, val customName: String = "") {
    val isOwn: Boolean get() = id.startsWith(OWN)

    companion object {
        /** A recording of the user begins with this. See [Recordings]. */
        const val OWN = "own_"

        /** What older versions called the only recording they could keep, and where it lies now. */
        const val OLD_CUSTOM = "custom"
        const val OLD_OWN = "own_all"
        const val OLD_OWN_FAJR = "own_fajr"
        const val DEFAULT = "adhan_zahrani"

        /** What everyone got while the app had no adhan. A phone that still has it moves to the adhan. */
        const val OLD_DEFAULT = "tone_calm"
    }
}

data class Settings(
    val home: Home,
    /** Follow the phone's location when the app is opened. */
    val followLocation: Boolean = true,
    /** Null means the method of the country. */
    val method: Method? = null,
    val asrRule: AsrRule? = null,
    val adjustments: List<Int> = List(Prayer.entries.size) { 0 },
    val hijriShift: Int = 0,
    val alerts: AlertSettings = AlertSettings(),
    val sound: AdhanSound = AdhanSound(),
    /** The Fajr adhan has words of its own, so it can have its own recording. Null leaves it to the one of the others. */
    val fajrSound: AdhanSound? = null,
    /** Percent of the loudest the phone can do. */
    val volume: Int = 80,
    val fadeIn: Boolean = true,
    val clock24: Boolean = false,
    val night: Night = Night.SYSTEM,
    /** The colour of the app, an index of accents in ui/Theme.kt. */
    val accent: Int = 0,
    /** The pattern behind the clock and the screens, an index of Patterns.names in ui/Patterns.kt. */
    val pattern: Int = 0,
    val introDone: Boolean = false,
    /** The install in which the permissions of the phone were gone through. See [Phone.installedAt]. */
    val askedIn: Long = 0,
) {
    val calculation: CalculationSettings
        get() = CalculationSettings(
            method ?: Method.forCountry(home.country),
            asrRule ?: AsrRule.MAJORITY,
            adjustments,
        )

    val planner: Planner get() = Planner(home.place, home.zone, calculation, alerts, hijriShift)
}

/**
 * Settings live in device protected storage, because after a restart the adhan must sound even
 * before the phone is unlocked for the first time.
 */
class SettingsStore(context: Context) {
    private val prefs = context.deviceProtected().getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read(prefs) ?: Settings(home = Cities.guessHome(context)))

    val flow: StateFlow<Settings> get() = state
    val current: Settings get() = state.value

    @Synchronized
    fun update(change: (Settings) -> Settings): Settings {
        val next = change(state.value)
        if (next != state.value) {
            prefs.edit { write(next) }
            state.value = next
        }
        return next
    }

    /** Every stored value with its type, so that it can be put back as it was. */
    fun export(): String {
        prefs.edit(commit = true) { write(state.value) }
        val out = JSONObject()
        for ((key, value) in prefs.all) {
            val type = when (value) {
                is Boolean -> "b"
                is Int -> "i"
                is Float -> "f"
                is String -> "s"
                else -> continue
            }
            out.put("$type:$key", if (value is Float) value.toDouble() else value)
        }
        return out.toString()
    }

    /** Values that make no sense are left out by [read], and a copy without a place is refused. */
    @Synchronized
    fun import(copy: JSONObject): Boolean {
        val before = state.value
        prefs.edit(commit = true) {
            clear()
            for (typed in copy.keys()) {
                val key = typed.substringAfter(':')
                when (typed.substringBefore(':')) {
                    "b" -> putBoolean(key, copy.optBoolean(typed))
                    "i" -> putInt(key, copy.optInt(typed))
                    "f" -> putFloat(key, copy.optDouble(typed, 0.0).toFloat())
                    "s" -> putString(key, copy.optString(typed))
                }
            }
        }
        val restored = try {
            read(prefs)
        } catch (_: IllegalArgumentException) {
            null
        }
        // A recording is not part of the copy, so a sound that needs one goes back to an adhan of the app.
        val next = restored?.let { it.copy(sound = it.sound.builtin(before.sound), fajrSound = it.fajrSound?.builtin(before.fajrSound)) }
        prefs.edit(commit = true) {
            clear()
            write(next ?: before)
        }
        state.value = next ?: before
        return next != null
    }

    private fun AdhanSound.builtin(here: AdhanSound?): AdhanSound =
        if (isOwn) here?.takeIf { it.isOwn } ?: AdhanSound() else this

    /** Forgets everything, as if the app was just installed. */
    @Synchronized
    fun wipe(context: Context) {
        prefs.edit(commit = true) { clear() }
        state.value = Settings(home = Cities.guessHome(context))
    }

    private fun read(p: SharedPreferences): Settings? {
        val zone = p.getString("zone", null) ?: return null
        val alerts = AlertSettings()
        return Settings(
            home = Home(
                city = p.getString("city", "").orEmpty(),
                country = p.getString("country", "").orEmpty(),
                place = Place(p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble()),
                zoneId = zone,
            ),
            followLocation = p.getBoolean("follow", true),
            method = p.getString("method", null)?.let { name -> Method.entries.find { it.name == name } },
            asrRule = p.getString("asr", null)?.let { name -> AsrRule.entries.find { it.name == name } },
            adjustments = p.numbers("adjust", List(Prayer.entries.size) { 0 }),
            hijriShift = p.getInt("hijri", 0),
            alerts = AlertSettings(
                bells = p.numbers("bells", alerts.bells.map { if (it) 1 else 0 }).map { it == 1 },
                leads = p.numbers("leads", alerts.leads),
                morning = p.getBoolean("morning", alerts.morning),
                morningAfterFajr = p.getInt("morningAfter", alerts.morningAfterFajr),
                evening = p.getBoolean("evening", alerts.evening),
                eveningAfterAsr = p.getInt("eveningAfter", alerts.eveningAfterAsr),
                hourly = p.getBoolean("hourly", alerts.hourly),
                kahf = p.getBoolean("kahf", alerts.kahf),
                kahfMinute = p.getInt("kahfMinute", alerts.kahfMinute),
                salawat = p.getBoolean("salawat", alerts.salawat),
                silence = p.getBoolean("silence", alerts.silence),
                silenceAfter = p.getInt("silenceAfter", alerts.silenceAfter),
                silenceFor = p.getInt("silenceFor", alerts.silenceFor),
                suhoor = p.getBoolean("suhoor", alerts.suhoor),
                suhoorBefore = p.getInt("suhoorBefore", alerts.suhoorBefore),
            ),
            sound = p.sound("sound") ?: AdhanSound(),
            fajrSound = p.sound("fajrSound"),
            volume = p.getInt("volume", 80),
            fadeIn = p.getBoolean("fadeIn", true),
            clock24 = p.getBoolean("clock24", false),
            night = Night.entries.getOrElse(p.getInt("night", 0)) { Night.SYSTEM },
            accent = p.getInt("accent", 0).coerceIn(0, ACCENTS - 1),
            pattern = p.getInt("pattern", 0).coerceIn(0, PATTERNS - 1),
            introDone = p.getBoolean("introDone", false),
            askedIn = p.getString("askedIn", null)?.toLongOrNull() ?: 0,
        )
    }

    private fun SharedPreferences.Editor.write(s: Settings) {
        putString("city", s.home.city)
        putString("country", s.home.country)
        putFloat("lat", s.home.place.latitude.toFloat())
        putFloat("lon", s.home.place.longitude.toFloat())
        putString("zone", s.home.zoneId)
        putBoolean("follow", s.followLocation)
        putString("method", s.method?.name)
        putString("asr", s.asrRule?.name)
        putString("adjust", s.adjustments.joinToString(","))
        putInt("hijri", s.hijriShift)
        putString("bells", s.alerts.bells.joinToString(",") { if (it) "1" else "0" })
        putString("leads", s.alerts.leads.joinToString(","))
        putBoolean("morning", s.alerts.morning)
        putInt("morningAfter", s.alerts.morningAfterFajr)
        putBoolean("evening", s.alerts.evening)
        putInt("eveningAfter", s.alerts.eveningAfterAsr)
        putBoolean("hourly", s.alerts.hourly)
        putBoolean("kahf", s.alerts.kahf)
        putInt("kahfMinute", s.alerts.kahfMinute)
        putBoolean("salawat", s.alerts.salawat)
        putBoolean("silence", s.alerts.silence)
        putInt("silenceAfter", s.alerts.silenceAfter)
        putInt("silenceFor", s.alerts.silenceFor)
        putBoolean("suhoor", s.alerts.suhoor)
        putInt("suhoorBefore", s.alerts.suhoorBefore)
        putString("sound", s.sound.id)
        putString("soundName", s.sound.customName)
        putString("fajrSound", s.fajrSound?.id)
        putString("fajrSoundName", s.fajrSound?.customName)
        putInt("volume", s.volume)
        putBoolean("fadeIn", s.fadeIn)
        putBoolean("clock24", s.clock24)
        putInt("night", s.night.ordinal)
        putInt("accent", s.accent)
        putInt("pattern", s.pattern)
        putBoolean("introDone", s.introDone)
        putString("askedIn", s.askedIn.toString())
    }

    private fun SharedPreferences.sound(key: String): AdhanSound? {
        val id = when (val stored = getString(key, null)) {
            null, AdhanSound.OLD_DEFAULT -> return null
            AdhanSound.OLD_CUSTOM -> if (key == "sound") AdhanSound.OLD_OWN else AdhanSound.OLD_OWN_FAJR
            else -> stored
        }
        return AdhanSound(id, getString("${key}Name", "").orEmpty())
    }

    private fun SharedPreferences.numbers(key: String, default: List<Int>): List<Int> =
        getString(key, null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.takeIf { it.size == default.size } ?: default
}

/** How many colours and patterns the app offers. The look itself is in ui/Theme.kt and ui/Patterns.kt. */
const val ACCENTS = 8
const val PATTERNS = 6

/** Storage that can be read before the first unlock after a restart. Android 6 has no such thing and no need of it. */
fun Context.deviceProtected(): Context =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) createDeviceProtectedStorageContext() else this
