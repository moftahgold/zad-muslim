package com.zadalmuslim.app

import android.app.Application
import android.content.Context
import com.zadalmuslim.app.alarm.Notices
import com.zadalmuslim.app.data.Progress
import com.zadalmuslim.app.data.SettingsStore

/**
 * This also starts before the first unlock after a restart, when only device protected storage can
 * be read. What needs the rest is made on first use.
 */
class ZadApp : Application() {
    lateinit var settings: SettingsStore
        private set

    val progress: Progress by lazy { Progress(this) }

    override fun onCreate() {
        super.onCreate()
        settings = SettingsStore(this)
        Notices.makeChannels(this)
    }
}

val Context.zad: ZadApp get() = applicationContext as ZadApp
