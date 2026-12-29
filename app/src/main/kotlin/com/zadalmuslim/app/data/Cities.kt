package com.zadalmuslim.app.data

import android.content.Context
import android.telephony.TelephonyManager
import com.zadalmuslim.core.Place
import java.io.BufferedReader
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

private val ARABIC: Locale = Locale.forLanguageTag("ar")

class City(
    val arabic: String,
    val latin: String,
    val country: String,
    val place: Place,
    val zoneId: String,
    val people: Int,
) {
    val name: String get() = arabic.ifEmpty { latin }
    val home: Home get() = Home(name, country, place, zoneId)
    val countryName: String get() = Locale.Builder().setRegion(country).build().getDisplayCountry(ARABIC)
}

/**
 * Cities of the world from GeoNames (CC BY 4.0), largest first, inside the app: places are named
 * and found with no connection.
 */
class Cities private constructor(val all: List<City>) {

    /**
     * The city a place belongs to. Mostly the nearest one, but a suburb does not win over the
     * large city it is part of when they are a few streets apart.
     */
    fun nearest(place: Place): City {
        val east = cos(Math.toRadians(place.latitude))
        return all.minBy { city ->
            val y = city.place.latitude - place.latitude
            val x = wrap(city.place.longitude - place.longitude) * east
            sqrt(x * x + y * y) * KM_PER_DEGREE - 1.5 * ln(city.people + 1.0)
        }
    }

    fun search(text: String, limit: Int = 60): List<City> {
        val wanted = plain(text)
        if (wanted.isEmpty()) return emptyList()
        val starts = ArrayList<City>()
        val holds = ArrayList<City>()
        for (city in all) {
            val names = listOf(plain(city.arabic), plain(city.latin))
            when {
                names.any { it.startsWith(wanted) || it.removePrefix("ال").startsWith(wanted) } -> starts += city
                names.any { wanted in it } -> holds += city
            }
            if (starts.size >= limit) break
        }
        return (starts + holds).take(limit)
    }

    fun inCountry(country: String, limit: Int = 40): List<City> =
        all.asSequence().filter { it.country == country }.take(limit).toList()

    companion object {
        private const val KM_PER_DEGREE = 111.2

        @Volatile
        private var loaded: Cities? = null

        /** Reads about 35 thousand cities, so call it away from the main thread. */
        fun load(context: Context): Cities = loaded ?: synchronized(this) {
            loaded ?: Cities(open(context).use(::read)).also { loaded = it }
        }

        private fun open(context: Context) = context.assets.open("cities.txt").bufferedReader()

        /** One country with one time zone. In the file its cities stand together, in the order of the regions. */
        private class Region(val country: String, val zone: String, val size: Int, val largest: City)

        /** The file begins with the regions. tools/make_cities.py tells how it is laid out. */
        private fun regions(file: BufferedReader): List<Region> = List(file.readLine().toInt()) {
            val f = file.readLine().split('\t')
            Region(f[0], f[1], f[2].toInt(), City(f[3], f[4], f[0], place(f[5].toInt(), f[6].toInt()), f[1], f[7].toInt()))
        }

        /** After the regions come the cities, one column after the other. */
        private fun read(file: BufferedReader): List<City> {
            val regions = regions(file)
            val size = regions.sumOf { it.size }
            val arabic = Array(size) { file.readLine() }
            val latin = Array(size) { file.readLine() }
            val latitude = numbers(file, size)
            val longitude = numbers(file, size)
            val people = numbers(file, size)
            var at = 0
            return regions.flatMap { region ->
                List(region.size) {
                    City(arabic[at], latin[at], region.country, place(latitude[at], longitude[at]), region.zone, people[at++])
                }
            }.sortedByDescending { it.people }
        }

        /** Numbers of which the file has only the step from each to the next. */
        private fun numbers(file: BufferedReader, size: Int): IntArray {
            var last = 0
            return IntArray(size) {
                last += file.readLine().toInt()
                last
            }
        }

        private fun place(latitude: Int, longitude: Int) = Place(latitude / 1e4, longitude / 1e4)

        /**
         * A first guess with no permission at all: the largest city in the phone's time zone, in the
         * country of its mobile network when that is known. The regions are enough for it, so it is quick.
         */
        fun guessHome(context: Context): Home {
            val zone = TimeZone.getDefault().id
            val phone = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            val country = phone?.networkCountryIso?.uppercase(Locale.ROOT).orEmpty()
            val regions = open(context).use(::regions).sortedByDescending { it.largest.people }
            val region = regions.find { it.zone == zone && (it.country == country || country.isEmpty()) }
                ?: regions.find { it.country == country }
            return region?.largest?.home ?: MAKKAH
        }

        private val MAKKAH = Home("مكة المكرمة", "SA", Place(21.4225, 39.8262), "Asia/Riyadh")

        private fun wrap(degrees: Double): Double = if (abs(degrees) > 180) 360 - abs(degrees) else degrees

        /** Letters people type in more than one way are made the same, so that every spelling finds the city. */
        fun plain(text: String): String = buildString {
            for (c in text.trim().lowercase(Locale.ROOT)) {
                when (c) {
                    'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                    'ى' -> append('ي')
                    'ة' -> append('ه')
                    'ؤ' -> append('و')
                    'ئ' -> append('ي')
                    in '\u064b'..'\u0652', 'ـ', '‘', '’', '\'' -> Unit
                    else -> append(LATIN[c] ?: c)
                }
            }
        }

        private val LATIN: Map<Char, Char> = buildMap {
            fun put(plain: Char, marked: String) = marked.forEach { put(it, plain) }
            put('a', "āàáâãäåăą")
            put('e', "ēèéêëėęě")
            put('i', "īìíîïıį")
            put('o', "ōòóôõöøő")
            put('u', "ūùúûüůű")
            put('h', "ḩḥĥ")
            put('s', "şṣšśș")
            put('t', "ţṭťț")
            put('d', "ḑḍď")
            put('z', "z̧ẓžźż")
            put('g', "ğģ")
            put('c', "çčć")
            put('n', "ñńň")
            put('l', "łľĺ")
            put('r', "řŕ")
            put('y', "ýÿ")
        }
    }
}
