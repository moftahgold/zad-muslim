package com.zadalmuslim.app

import android.app.Application
import android.content.Context
import android.telephony.TelephonyManager
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.Cities
import com.zadalmuslim.app.data.Home
import com.zadalmuslim.core.Place
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone

/** The list of cities inside the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CitiesTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val zone = TimeZone.getDefault()

    @After
    fun back() = TimeZone.setDefault(zone)

    private fun guess(zone: String, country: String): Home {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        shadowOf(app.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).setNetworkCountryIso(country)
        return Cities.guessHome(app)
    }

    @Test
    fun `cities are read whole, the largest first`() {
        val all = Cities.load(app).all
        assertEquals(35404, all.size)
        assertTrue(all.zipWithNext().all { (a, b) -> a.people >= b.people })
        val zones = TimeZone.getAvailableIDs().toSet()
        assertTrue(all.all { it.latin.isNotBlank() && it.zoneId in zones })
        val benghazi = all.single { it.country == "LY" && it.arabic == "بنغازي" }
        assertEquals("Benghazi", benghazi.latin)
        assertEquals("Africa/Tripoli", benghazi.zoneId)
        assertEquals(Place(32.1149, 20.0686), benghazi.place)
    }

    @Test
    fun `a city is found by its name and by its place`() {
        val cities = Cities.load(app)
        assertEquals("مكة المكرمة", cities.search("مكه").first().name)
        assertEquals("LY", cities.search("Tripoli").first().country)
        assertEquals("القاهرة", cities.nearest(Place(30.05, 31.25)).name)
        assertEquals("سبها", cities.inCountry("LY").first { it.latin == "Sabha" }.name)
    }

    @Test
    fun `the first guess is the largest city of the time zone, in the country of the network`() {
        assertEquals("طرابلس", guess("Africa/Tripoli", "").city)
        assertEquals("طرابلس", guess("Africa/Tripoli", "ly").city)
        assertEquals("القاهرة", guess("Europe/Paris", "eg").city)
        assertEquals("مكة المكرمة", guess("Etc/GMT+12", "").city)
        // The cities are sorted by size, so the first of each region is its largest.
        for (city in Cities.load(app).all.distinctBy { it.zoneId to it.country }) {
            assertEquals(city.home, guess(city.zoneId, city.country))
        }
    }
}
