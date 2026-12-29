package com.zadalmuslim.app

import android.app.Application
import android.content.Context
import com.zadalmuslim.app.alarm.Notices
import com.zadalmuslim.app.data.AdhanSound
import com.zadalmuslim.app.data.Progress
import com.zadalmuslim.app.data.Recordings
import com.zadalmuslim.app.data.SettingsStore

/**
 * This also starts before the first unlock after a restart, when only device protected storage can
 * be read. What needs the rest is made on first use.
 */
class ZadApp : Application() {
    lateinit var settings: SettingsStore
        private set

    lateinit var recordings: Recordings
        internal set

    val progress: Progress by lazy { Progress(this) }

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        recordings = Recordings(this)
        recordings.takeOver(settings.current)
        // Android gives the settings back after a new install, but not the recordings.
        settings.update { s ->
            s.copy(
                sound = s.sound.takeUnless { it.isOwn && !recordings.has(it) } ?: AdhanSound(),
                fajrSound = s.fajrSound?.takeUnless { it.isOwn && !recordings.has(it) },
            )
        }
        Notices.makeChannels(this)
    }
}

val Context.zad: ZadApp get() = applicationContext as ZadApp
