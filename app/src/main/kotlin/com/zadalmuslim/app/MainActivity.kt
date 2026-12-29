package com.zadalmuslim.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zadalmuslim.app.alarm.Alarms
import com.zadalmuslim.app.ui.ZadRoot

class MainActivity : ComponentActivity() {
    /** What a notification or a bubble asked to open. */
    private var request by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) request = intent?.getStringExtra(OPEN)
        setContent { ZadRoot(request, onRequestDone = { request = null }) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        request = intent.getStringExtra(OPEN)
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
