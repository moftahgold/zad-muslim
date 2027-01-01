package com.zadalmuslim.app

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Home
import com.zadalmuslim.app.data.Muezzins
import com.zadalmuslim.app.data.Recordings
import com.zadalmuslim.app.data.Settings
import com.zadalmuslim.app.data.SettingsStore
import com.zadalmuslim.app.data.deviceProtected
import com.zadalmuslim.core.Place
import com.zadalmuslim.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Which adhan sounds at which prayer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SoundsTest {
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val fresh = Settings(Home("بنغازي", "LY", Place(32.12, 20.07), "Africa/Tripoli"))
    private fun Settings.idAt(prayer: Prayer) = Sounds.at(prayer, this).id

    @Test
    fun `a new phone has the first muezzin, and Fajr a Fajr adhan`() {
        assertEquals(AdhanSound.DEFAULT, fresh.idAt(Prayer.MAGHRIB))
        assertEquals(Sounds.builtin().first().id, AdhanSound.DEFAULT)
        assertTrue(fresh.idAt(Prayer.FAJR) != fresh.idAt(Prayer.MAGHRIB))
        assertEquals("أذان الفجر", Sounds.name(Sounds.at(Prayer.FAJR, fresh)))
    }

    @Test
    fun `the muezzin chosen calls every prayer, with no choice of its own for Fajr`() {
        for (muezzin in Sounds.builtin()) {
            val chosen = Sounds.choose(fresh.copy(fajrSound = AdhanSound("own_1")), AdhanSound(muezzin.id))
            for (prayer in Prayer.prayers.filter { it != Prayer.FAJR }) assertEquals(muezzin.id, chosen.idAt(prayer))
            assertNull(chosen.fajrSound)
            assertEquals(muezzin.name, Sounds.name(Sounds.at(Prayer.DHUHR, chosen)))
        }
    }

    @Test
    fun `a sound the app no longer offers gives way to the first muezzin`() {
        for (old in listOf("adhan_khalaf", "adhan_ozcan", "tone_clear", "own_1")) {
            assertEquals(AdhanSound.DEFAULT, fresh.copy(sound = AdhanSound(old)).idAt(Prayer.ISHA))
        }
    }

    @Test
    fun `recordings keep their names, are found again after a restart, and go away with their file`() {
        org.robolectric.shadows.ShadowMediaPlayer.setMediaInfoProvider { org.robolectric.shadows.ShadowMediaPlayer.MediaInfo(141_000, 0) }
        val recordings = Recordings(app)
        val a = recordings.add("a".byteInputStream(), " مؤذن مسجدنا ", fajr = false)
        val b = recordings.add("b".byteInputStream(), "العفاسي", fajr = true, muezzin = "afasy_fajr")
        assertEquals(listOf("مؤذن مسجدنا", "العفاسي"), Recordings(app).flow.value.map { it.name })
        assertEquals(141_000, a.length)
        // A second try at the same muezzin takes the place of the first.
        val again = recordings.add("c".byteInputStream(), "العفاسي", fajr = true, muezzin = "afasy_fajr")
        assertEquals(b.id, again.id)
        assertEquals("c", recordings.file(b.id).readText())
        recordings.remove(a.id)
        assertEquals(listOf(b.id), Recordings(app).flow.value.map { it.id })
        assertTrue(!recordings.has(AdhanSound(a.id)) && recordings.has(AdhanSound(b.id)))
        recordings.wipe()
        assertTrue(Recordings(app).flow.value.isEmpty())
    }

    @Test
    fun `the recording of an older version stays chosen under its name`() {
        val prefs = app.deviceProtected().getSharedPreferences("settings", Context.MODE_PRIVATE)
        SettingsStore(app).update { fresh.copy(introDone = true) }
        prefs.edit(commit = true) { putString("sound", "custom").putString("soundName", "مؤذن حيّنا") }
        val folder = java.io.File(app.deviceProtected().filesDir, "adhan").apply { mkdirs() }
        java.io.File(folder, "all").writeText("x")
        val settings = SettingsStore(app).current
        val recordings = Recordings(app).apply { takeOver(settings) }
        assertEquals("مؤذن حيّنا", recordings.flow.value.single().name)
        assertEquals(recordings.flow.value.single().id, settings.sound.id)
        assertTrue(recordings.has(settings.sound))
    }

    @Test
    fun `every famous muezzin has a name and a page`() {
        val all = Muezzins.load(app).groups.flatMap { it.muezzins }
        assertTrue(all.size >= 25 && all.any { it.fajr })
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.page.startsWith("https://") && it.name.isNotBlank() })
    }
}
