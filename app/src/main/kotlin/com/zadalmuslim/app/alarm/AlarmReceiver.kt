package com.zadalmuslim.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager

/** The system calls this at the time of each event, with the phone held awake until it returns. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = Alarms.eventOf(intent)
        try {
            if (event != null) Events.handle(context, event, System.currentTimeMillis())
        } finally {
            Alarms.armAll(context)
        }
    }
}

/** Puts every alarm back after something that removes or shifts them. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Other apps can reach this receiver, so only the messages of the system are acted on.
        if (intent.action !in ACTIONS) return
        val lock = (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "zad:boot")
        lock.acquire(20_000)
        try {
            Alarms.armAll(context)
            Events.catchUp(context, System.currentTimeMillis(), started = intent.action in STARTED)
            if (intent.action == Intent.ACTION_TIMEZONE_CHANGED) Events.zoneChanged(context)
        } finally {
            if (lock.isHeld) lock.release()
        }
    }

    companion object {
        private val STARTED = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON",
        )
        private val ACTIONS = STARTED + setOf(
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
