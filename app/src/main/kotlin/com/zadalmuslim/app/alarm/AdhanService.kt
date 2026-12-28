package com.zadalmuslim.app.alarm

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.zadalmuslim.app.data.deviceProtected
import com.zadalmuslim.app.zad
import com.zadalmuslim.core.Event
import com.zadalmuslim.core.MINUTE_MS
import com.zadalmuslim.core.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.roundToInt

/** What the adhan screen shows. */
data class AdhanState(
    val event: Event,
    val playing: Boolean,
    val elapsed: Int = 0,
    val length: Int = 0,
    val volume: Int = 80,
    val snoozedTo: Long = 0,
)

/**
 * Plays the adhan. It sounds as an alarm does: also when the phone is silent, vibrating, locked, in
 * airplane mode, or in Do Not Disturb with alarms allowed.
 */
class AdhanService : Service() {
    private lateinit var audio: AudioManager
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    private var wake: PowerManager.WakeLock? = null
    private var event: Event? = null
    private var fade = 1f

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            PLAY -> Alarms.eventOf(intent)?.let(::begin) ?: finish()
            STOP -> finish()
            SNOOZE -> snooze()
            VOLUME -> setVolume(intent.getIntExtra("volume", 80), byUser = true)
            else -> finish()
        }
        return START_NOT_STICKY
    }

    private fun begin(event: Event) {
        this.event = event
        val settings = zad.settings.current
        val sound = settings.soundFor(event.prayer)
        val ownFajr = event.prayer == Prayer.FAJR && settings.fajrSound != null
        // The notification first: the system allows a few seconds for it, and it opens the screen.
        try {
            ServiceCompat.startForeground(
                this, Notices.ADHAN_ID, Notices.playing(this, event, Sounds.name(sound)),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        } catch (e: RuntimeException) {
            // Newer phones may still refuse here even though the service was started.
            Log.w(TAG, "foreground refused", e)
            Notices.adhanFromSystem(this, event)
            stopSelf()
            return
        }
        release()
        wake = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zad:adhan").apply { acquire(LONGEST) }
        if (!takeFocus()) {
            finish()
            return
        }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(attributes)
                Sounds.open(this@AdhanService, sound, ownFajr, this)
                setOnCompletionListener { finish() }
                setOnErrorListener { _, _, _ -> finish(); true }
            }
        } catch (e: Exception) {
            Log.w(TAG, "cannot play", e)
            Notices.adhanFromSystem(this, event)
            finish(keepNotice = true)
            return
        }
        keepOwnVolume()
        fade = if (settings.fadeIn) FADE_FROM else 1f
        setVolume(settings.volume, byUser = false)
        player?.start()
        handler.post(tick)
        handler.postDelayed(::finish, LONGEST)
        AdhanActivity.openIfAllowed(this, event)
    }

    private val tick = object : Runnable {
        override fun run() {
            val p = player ?: return
            if (fade < 1f) {
                fade = (fade + (1f - FADE_FROM) * TICK / FADE_TIME).coerceAtMost(1f)
                p.setVolume(fade, fade)
            }
            val event = event ?: return
            state.value = AdhanState(event, true, p.currentPosition, p.duration, state.value?.volume ?: 80)
            handler.postDelayed(this, TICK.toLong())
        }
    }

    /**
     * The chosen level is a share of the phone's alarm volume, which is put back when the adhan ends.
     * It is also written down, in case the phone switches off in the middle.
     */
    private fun setVolume(percent: Int, byUser: Boolean) {
        val top = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        val level = if (percent <= 0) 0 else (top * percent / 100f).roundToInt().coerceAtLeast(1)
        try {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, level, 0)
        } catch (e: SecurityException) {
            Log.w(TAG, "volume refused", e)
        }
        // Many phones do not let the alarm volume reach zero, so silence is made in the player.
        if (percent <= 0) {
            fade = 1f
            player?.setVolume(0f, 0f)
        } else {
            player?.setVolume(fade, fade)
        }
        event?.let { state.value = (state.value ?: AdhanState(it, true)).copy(volume = percent) }
        if (byUser && percent > 0) zad.settings.update { it.copy(volume = percent) }
    }

    private fun keepOwnVolume() {
        val prefs = prefs(this)
        if (prefs.getInt(OWN, -1) < 0) prefs.edit { putInt(OWN, audio.getStreamVolume(AudioManager.STREAM_ALARM)) }
    }

    private fun takeFocus(): Boolean {
        val listener = AudioManager.OnAudioFocusChangeListener { change ->
            // A call came in, or something else needs the speaker for good.
            if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) finish()
        }
        val answer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(listener, handler)
                .build()
            focus = request
            audio.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            audio.requestAudioFocus(listener, AudioManager.STREAM_ALARM, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
        }
        // Refused only during a call. Otherwise the adhan matters more than the answer.
        return answer == AudioManager.AUDIOFOCUS_REQUEST_GRANTED ||
            audio.mode == AudioManager.MODE_NORMAL
    }

    private fun snooze() {
        val event = event
        if (event != null) {
            val at = System.currentTimeMillis() + Events.SNOOZE_MS
            Alarms.snooze(this, event, at)
            state.value = state.value?.copy(snoozedTo = at)
        }
        finish()
    }

    private fun finish(keepNotice: Boolean = false) {
        val event = event
        release()
        ServiceCompat.stopForeground(
            this, if (keepNotice) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
        if (event != null) {
            state.value = state.value?.copy(playing = false)
            if (!keepNotice) Notices.ended(this, event)
        }
        stopSelf()
    }

    private fun finish() = finish(keepNotice = false)

    private fun release() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) focus?.let(audio::abandonAudioFocusRequest)
        focus = null
        restoreVolume(this)
        wake?.let { if (it.isHeld) it.release() }
        wake = null
    }

    override fun onDestroy() {
        release()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "Adhan"
        private const val PLAY = "play"
        const val STOP = "stop"
        const val SNOOZE = "snooze"
        private const val VOLUME = "volume"
        private const val OWN = "ownVolume"
        private const val LONGEST = 8 * MINUTE_MS
        private const val TICK = 250
        private const val FADE_TIME = 20_000f
        private const val FADE_FROM = 0.08f

        private val state = MutableStateFlow<AdhanState?>(null)
        val flow: StateFlow<AdhanState?> get() = state

        private val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        /** False when the phone does not allow the service to start now. */
        fun play(context: Context, event: Event): Boolean = try {
            state.value = AdhanState(event, playing = true, volume = context.zad.settings.current.volume)
            ContextCompat.startForegroundService(context, command(context, PLAY).putExtras(Alarms.extrasOf(event)))
            true
        } catch (e: RuntimeException) {
            Log.w(TAG, "service refused", e)
            state.value = null
            false
        }

        fun send(context: Context, action: String) {
            if (state.value?.playing == true) context.startService(command(context, action))
        }

        fun volume(context: Context, percent: Int) {
            if (state.value?.playing == true) context.startService(command(context, VOLUME).putExtra("volume", percent))
        }

        fun pending(context: Context, action: String): PendingIntent = PendingIntent.getService(
            context, action.hashCode(), command(context, action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** Gives the phone its own alarm volume back, also after a switch off in the middle of an adhan. */
        fun restoreVolume(context: Context) {
            val prefs = prefs(context)
            val own = prefs.getInt(OWN, -1)
            if (own < 0) return
            try {
                (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                    .setStreamVolume(AudioManager.STREAM_ALARM, own, 0)
            } catch (e: SecurityException) {
                Log.w(TAG, "volume refused", e)
            }
            prefs.edit { remove(OWN) }
        }

        private fun command(context: Context, action: String) =
            Intent(context, AdhanService::class.java).setAction(action)

        private fun prefs(context: Context) =
            context.deviceProtected().getSharedPreferences("adhan", Context.MODE_PRIVATE)
    }
}
