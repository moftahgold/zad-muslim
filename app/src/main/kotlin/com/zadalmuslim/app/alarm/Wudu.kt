package com.zadalmuslim.app.alarm

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.zadalmuslim.app.data.Words
import com.zadalmuslim.app.data.Words.arabic
import com.zadalmuslim.core.Prayer
import java.util.Locale

/**
 * The warning before a prayer, spoken: a reminder to make wudu, the time left, and a short hadith.
 * It uses the voice of the phone. Where the phone has no Arabic voice, the usual sound of a notification plays instead.
 * It stays quiet when the phone is on silent or on do not disturb, as any notification would.
 */
object Wudu {
    /** Sahih Muslim 224. */
    private const val HADITH = "قال رسول الله صلى الله عليه وسلم: لا تُقبَلُ صلاةٌ بغيرِ طُهور."

    fun words(prayer: Prayer, minutesLeft: Int): String =
        "تنبيه للوضوء. بقي على صلاة ${prayer.arabic} ${Words.minutes(minutesLeft)}. $HADITH"

    fun speak(context: Context, prayer: Prayer, minutesLeft: Int) {
        val app = context.applicationContext
        if (!mayMakeSound(app)) return
        val lock = (app.getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zad:wudu")
        lock.acquire(LONGEST_MS)
        val main = Handler(Looper.getMainLooper())
        var voice: TextToSpeech? = null
        var over = false
        fun end(fallback: Boolean) {
            if (over) return
            over = true
            if (fallback) chime(app)
            voice?.shutdown()
            if (lock.isHeld) lock.release()
        }
        main.postDelayed({ end(fallback = false) }, LONGEST_MS)
        voice = try {
            TextToSpeech(app) { status ->
                main.post {
                    val tts = voice
                    if (status != TextToSpeech.SUCCESS || tts == null) return@post end(fallback = true)
                    val arabic = Locale("ar")
                    if (tts.isLanguageAvailable(arabic) < TextToSpeech.LANG_AVAILABLE) return@post end(fallback = true)
                    tts.language = arabic
                    tts.setSpeechRate(0.9f)
                    tts.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            main.post { end(fallback = false) }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            main.post { end(fallback = true) }
                        }
                    })
                    if (tts.speak(words(prayer, minutesLeft), TextToSpeech.QUEUE_FLUSH, Bundle(), "wudu") != TextToSpeech.SUCCESS) end(fallback = true)
                }
            }
        } catch (_: RuntimeException) {
            null
        }
        if (voice == null) end(fallback = true)
    }

    /** Silent, vibrate only, do not disturb or a call: the reminder stays a notification that makes no sound. */
    private fun mayMakeSound(context: Context): Boolean {
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val notices = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (notices.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return false
        }
        return true
    }

    private fun chime(context: Context) {
        try {
            RingtoneManager.getRingtone(context, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))?.play()
        } catch (_: RuntimeException) {
            // No sound then; the notification is still there.
        }
    }

    private const val LONGEST_MS = 25_000L
}
