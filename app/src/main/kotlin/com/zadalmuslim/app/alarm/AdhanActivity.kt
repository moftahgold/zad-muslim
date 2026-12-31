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
import androidx.lifecycle.lifecycleScope
import com.zadalmuslim.app.MainActivity
import com.zadalmuslim.app.ui.AdhanScreen
import com.zadalmuslim.app.ui.ZadTheme
import com.zadalmuslim.app.ui.isNight
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Event
import kotlinx.coroutines.launch

/** The adhan screen. It lights the screen and shows over the lock without unlocking the phone. */
class AdhanActivity : ComponentActivity() {
    private var event by mutableStateOf<Event?>(null)
    private var left = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        showOverLock()
        event = Alarms.eventOf(intent)
        if (event == null) {
            finish()
            return
        }
        leaveWhenEnded()
        setContent {
            val settings by zad.settings.flow.collectAsStateWithLifecycle()
            val state by AdhanService.flow.collectAsStateWithLifecycle()
            val shown = event ?: return@setContent
            ZadTheme(isNight(settings.night), settings.accent, settings.pattern) {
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

    /** True once the adhan of this screen has ended, not while it is about to start. */
    private fun ended(state: AdhanState?) = state != null && state.event.id == event?.id && !state.playing

    /**
     * An adhan that nobody touched must not keep the screen lit after it ends. Nor may its screen stay
     * behind when the phone goes dark: older phones light up only for a new one at the next prayer.
     */
    private fun leaveWhenEnded() = lifecycleScope.launch {
        AdhanService.flow.collect { state ->
            if (state?.playing == true) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            if (left && ended(state)) finish()
        }
    }

    override fun onStart() {
        super.onStart()
        left = false
    }

    override fun onStop() {
        super.onStop()
        left = true
        if (ended(AdhanService.flow.value)) finish()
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
