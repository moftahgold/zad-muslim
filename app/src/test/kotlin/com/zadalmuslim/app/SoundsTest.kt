package com.zadalmuslim.app

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import com.zadalmuslim.app.alarm.Sounds
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Home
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
        val own = fresh.copy(sound = AdhanSound(AdhanSound.CUSTOM, "مؤذن مسجدنا"))
        assertEquals("مؤذن مسجدنا", Sounds.name(Sounds.at(Prayer.FAJR, own)))
        assertEquals(fajr, own.copy(fajrSound = AdhanSound(fajr)).idAt(Prayer.FAJR))
        assertEquals(AdhanSound.CUSTOM, own.copy(fajrSound = AdhanSound(fajr)).idAt(Prayer.ISHA))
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
}
