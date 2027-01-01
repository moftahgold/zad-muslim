package com.zadalmuslim.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.data.Mercator
import com.zadalmuslim.app.data.Mosques
import com.zadalmuslim.app.data.StreetMap
import com.zadalmuslim.app.data.TileId
import com.zadalmuslim.core.Place
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MosquesTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val index = """{"tiles":["https://streets.test/{z}-{x}-{y}"]}""".toByteArray()

    private fun tile(name: String) = javaClass.getResourceAsStream("/streets/$name")?.use { it.readBytes() }

    @Test
    fun `a mosque that comes in two squares of the street map is in the list once`() {
        val known = listOf(com.zadalmuslim.app.data.Mosque("العتيق", Place(32.1, 20.0)))
        val twice = com.zadalmuslim.app.data.Mosque("الصحابة", Place(32.2, 20.1))
        val all = Mosques.together(known, listOf(twice, twice.copy(), com.zadalmuslim.app.data.Mosque("العتيق", Place(32.10001, 20.0))))
        assertEquals(2, all.size)
        assertEquals(all.size, all.map { it.place }.toSet().size)
    }

    @Test
    fun `finds mosques around cities all over the world`() {
        val mosques = Mosques.get(app)
        val cities = mapOf(
            "Benghazi" to Place(32.1167, 20.0667), "Makkah" to Place(21.4225, 39.8262), "Cairo" to Place(30.0444, 31.2357),
            "Istanbul" to Place(41.0082, 28.9784), "Jakarta" to Place(-6.2088, 106.8456), "London" to Place(51.5074, -0.1278),
            "Dakar" to Place(14.7167, -17.4677), "New York" to Place(40.7128, -74.0060), "Auckland" to Place(-36.8485, 174.7633),
        )
        for ((city, place) in cities) {
            val near = Mosques.nearest(mosques.around(place), place, 5)
            assertEquals(city, 5, near.size)
            assertTrue("$city: ${near.first().second} m", near.first().second < 3_000)
            assertEquals(near, near.sortedBy { it.second })
        }
        // The middle of the sea, and where the days change.
        assertEquals(0, mosques.around(Place(0.0, -140.0)).size)
        mosques.around(Place(-17.7, 179.9))
        mosques.around(Place(-17.7, -179.9))
    }

    @Test
    fun `reads streets and keeps them for airplane mode`() = runBlocking {
        val folder = temporary.newFolder()
        val asked = ArrayList<String>()
        val id = TileId(14, 9105, 6647)
        val online = StreetMap(folder) { address ->
            asked += address
            if (address.endsWith("planet")) index else tile(address.substringAfterLast('/'))
        }
        val drawing = online.tile(id)
        assertNotNull(drawing)
        assertTrue(drawing!!.shapes.any { it.style == StreetMap.Style.STREET })
        assertTrue(drawing.shapes.any { it.style == StreetMap.Style.BUILDING })
        assertEquals(2, asked.size)

        val offline = StreetMap(folder) { null }
        assertNotNull(offline.tile(id))
        assertNull(offline.tile(TileId(14, 1, 1)))
    }

    @Test
    fun `is not upset by a broken answer`() = runBlocking {
        val whole = tile("14-9105-6647")!!
        for (answer in listOf("<html>sign in to the hotel</html>".toByteArray(), whole.copyOf(whole.size / 2))) {
            val streets = StreetMap(temporary.newFolder()) { if (it.endsWith("planet")) index else answer }
            assertNull(streets.tile(TileId(14, 9105, 6647)))
            assertNull(StreetMap(temporary.newFolder()) { answer }.tile(TileId(14, 9105, 6647)))
        }
    }

    @Test
    fun `puts places where the tiles are`() {
        val place = Place(32.1150, 20.0690)
        assertEquals(9105, (Mercator.x(place) * 16384).toInt())
        assertEquals(6647, (Mercator.y(place) * 16384).toInt())
        val back = Mercator.place(Mercator.x(place), Mercator.y(place))
        assertEquals(place.latitude, back.latitude, 1e-9)
        assertEquals(place.longitude, back.longitude, 1e-9)
    }
}
