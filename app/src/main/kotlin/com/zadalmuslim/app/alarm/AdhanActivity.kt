package com.zadalmuslim.app.alarm

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.ui.AdhanScreen
import com.zadalmuslim.app.ui.ZadTheme
import com.zadalmuslim.app.ui.isNight
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Event

/** The adhan screen. It lights the screen and shows over the lock without unlocking the phone. */
class AdhanActivity : ComponentActivity() {
    private var event by mutableStateOf<Event?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showOverLock()
        event = Alarms.eventOf(intent)
        if (event == null) {
            finish()
            return
        }
        setContent {
            val settings by zad.settings.flow.collectAsStateWithLifecycle()
            val state by AdhanService.flow.collectAsStateWithLifecycle()
            val shown = event ?: return@setContent
            ZadTheme(isNight(settings.night)) {
                AdhanScreen(
                    event = shown,
                    state = state?.takeIf { it.event.id == shown.id },
                    settings = settings,
                    onVolume = { AdhanService.volume(this, it) },
                    onStop = { AdhanService.send(this, AdhanService.STOP) },
                    onPlay = { AdhanService.play(this, shown) },
                    onSnooze = { AdhanService.send(this, AdhanService.SNOOZE) },
                    onOpenApp = {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    },
                    onClose = ::finish,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Alarms.eventOf(intent)?.let { event = it }
    }

    private fun showOverLock() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = android.media.AudioManager.STREAM_ALARM
    }

    companion object {
        fun intent(context: Context, event: Event): Intent = Intent(context, AdhanActivity::class.java)
            .putExtras(Alarms.extrasOf(event))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

        /**
         * On a locked phone the notification opens this screen by itself. While the phone is in use the
         * system would only show the notification, so the screen is opened here when the user has
         * allowed the app over other apps.
         */
        fun openIfAllowed(context: Context, event: Event) {
            val locked = (context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked
            if (locked || !Settings.canDrawOverlays(context)) return
            try {
                context.startActivity(intent(context, event))
            } catch (e: RuntimeException) {
                Log.w("Adhan", "screen refused", e)
            }
        }
    }
}
