package com.zadalmuslim.app.alarm

import android.app.NotificationManager
import android.content.Context
import androidx.core.content.edit
import com.zadalmuslim.app.data.deviceProtected

/**
 * Quiet during prayer, through the phone's own Do Not Disturb: calls and messages stay silent while
 * alarms, and so the next adhan, still sound. It needs the user's permission, and it never touches a
 * Do Not Disturb that the user turned on.
 */
object Silence {
    fun allowed(context: Context): Boolean = manager(context).isNotificationPolicyAccessGranted

    fun begin(context: Context, until: Long) {
        if (!allowed(context) || until <= System.currentTimeMillis()) return
        val manager = manager(context)
        if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
            manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            prefs(context).edit { putBoolean("ours", true) }
        }
    }

    fun end(context: Context) {
        val prefs = prefs(context)
        if (!prefs.getBoolean("ours", false)) return
        prefs.edit { putBoolean("ours", false) }
        val manager = manager(context)
        if (allowed(context) && manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS) {
            manager.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        }
    }

    private fun prefs(context: Context) =
        context.deviceProtected().getSharedPreferences("silence", Context.MODE_PRIVATE)

    private fun manager(context: Context) =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
}
