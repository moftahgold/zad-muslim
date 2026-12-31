package com.zadalmuslim.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.ui.ZadRoot

class MainActivity : ComponentActivity() {
    /** What a notification or a bubble asked to open. */
    private var request by mutableStateOf<String?>(null)

    /** A recording that another app sent or asked to open. */
    private var adhan by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The emerald opening screen is only for the moment the app starts.
        setTheme(R.style.Theme_Zad)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) take(intent)
        setContent { ZadRoot(request, onRequestDone = { request = null }, adhan, onAdhanDone = { adhan = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent?) {
        request = intent?.getStringExtra(OPEN)
        val sent = when (intent?.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            Intent.ACTION_VIEW -> intent.data
            else -> null
        }
        // Only what another app shares. The files of this app are not to be had by their address.
        adhan = sent?.takeIf { it.scheme == "content" && it.authority?.startsWith(packageName) != true }
    }

    override fun onResume() {
        super.onResume()
        // Opening the app always puts the alarms right, whatever happened to them.
        Alarms.armAll(this)
        // Remembers what is granted, so that the phone taking it back is noticed.
        Alarms.heldAgain(this)
        zad.progress.refreshDay()
    }

    companion object {
        const val OPEN = "open"
        const val OPEN_MORNING = "morning"
        const val OPEN_EVENING = "evening"
        const val OPEN_KAHF = "kahf"
        const val OPEN_PHONE = "phone"
    }
}
