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
    private val fajr = Sounds.builtin(fajr = true).first().id
    private fun Settings.idAt(prayer: Prayer) = Sounds.at(prayer, this).id

    @Test
    fun `a new phone has an adhan, and Fajr has its own`() {
        assertEquals(AdhanSound.DEFAULT, fresh.idAt(Prayer.MAGHRIB))
        assertEquals(fajr, fresh.idAt(Prayer.FAJR))
    }

    @Test
    fun `no adhan for the other prayers can sound at Fajr, nor the other way round`() {
        val others = Sounds.builtin(fajr = false).filter { it.fajr != null }
        assertTrue(others.size > 1)
        for (sound in others) assertEquals(sound.fajr, fresh.copy(sound = AdhanSound(sound.id)).idAt(Prayer.FAJR))
        val both = Sounds.builtin(fajr = true).map { it.id }.intersect(Sounds.builtin(fajr = false).map { it.id }.toSet())
        assertTrue(both.all { Sounds.find(AdhanSound(it))?.fajr == null })
        assertTrue(others.none { it.id in both } && fajr !in both)
    }

    @Test
    fun `a tone or a recording of the user is kept at Fajr until another is chosen`() {
        val tone = fresh.copy(sound = AdhanSound("tone_clear"))
        assertEquals("tone_clear", tone.idAt(Prayer.FAJR))
        val own = fresh.copy(sound = AdhanSound("own_1", "مؤذن مسجدنا"))
        assertEquals("مؤذن مسجدنا", Sounds.name(Sounds.at(Prayer.FAJR, own)))
        assertEquals(fajr, own.copy(fajrSound = AdhanSound(fajr)).idAt(Prayer.FAJR))
        assertEquals("own_1", own.copy(fajrSound = AdhanSound(fajr)).idAt(Prayer.ISHA))
    }

    @Test
    fun `a phone from before the adhans moves to them, and a choice stays`() {
        val prefs = app.deviceProtected().getSharedPreferences("settings", Context.MODE_PRIVATE)
        SettingsStore(app).update { fresh.copy(introDone = true) }
        prefs.edit(commit = true) { putString("sound", "tone_calm").putString("fajrSound", "tone_calm") }
        SettingsStore(app).current.let {
            assertEquals(AdhanSound.DEFAULT, it.sound.id)
            assertNull(it.fajrSound)
        }
        prefs.edit(commit = true) { putString("sound", "tone_clear") }
        assertEquals("tone_clear", SettingsStore(app).current.sound.id)
    }

    @Test
    fun `the first recording for the other prayers leaves Fajr with a Fajr adhan`() {
        val own = AdhanSound("own_1", "علي ملا")
        val chosen = Sounds.choose(fresh, own, fajr = false)
        assertEquals("own_1", chosen.idAt(Prayer.DHUHR))
        assertEquals(fajr, chosen.idAt(Prayer.FAJR))
        // Whoever lets Fajr follow keeps it so with the next recording.
        val follows = Sounds.choose(chosen.copy(fajrSound = null), AdhanSound("own_2", "عصام بخاري"), fajr = false)
        assertEquals("own_2", follows.idAt(Prayer.FAJR))
        assertEquals("own_1", Sounds.choose(fresh, own, fajr = true).idAt(Prayer.FAJR))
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
    fun `the list of muezzins is sound, and a newer one adds to it`() {
        val own = Muezzins.load(app)
        val all = own.flatMap { it.muezzins }
        assertTrue(all.size >= 25 && all.any { it.fajr })
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.page.startsWith("https://") && it.name.isNotBlank() })
        val newer = requireNotNull(
            Muezzins.parse(
                """{"groups":[{"t":"المسجد الحرام","i":[{"id":"mulla","n":"علي أحمد ملا","f":"https://x.test/m.ogg"},{"id":"new","n":"مؤذن جديد","f":"https://x.test/n.ogg"},
                {"id":"bad","n":"بلا أمان","f":"http://x.test/b.ogg"}]},{"t":"تركيا","i":[{"id":"tr","n":"مؤذن","p":"https://x.test"}]}]}""",
            ),
        )
        val merged = Muezzins.merge(own, newer)
        assertEquals("https://x.test/m.ogg", merged.first().muezzins.first { it.id == "mulla" }.file)
        assertTrue(merged.first().muezzins.any { it.id == "new" } && merged.last().title == "تركيا")
        assertTrue(merged.flatMap { it.muezzins }.none { it.id == "bad" })
        assertNull(Muezzins.parse("<html>"))
    }
}
