package com.nazemyomak.app.alarms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Wakes for the app's own alarm, and re-arms the plan after a reboot, an app update, a clock or time-zone change,
 * or when the user turns «Alarms & reminders» on or off. Missed alarms are dropped, never shown in a burst.
 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val post = intent.action == AlarmScheduler.ACTION_FIRE ||
            intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_TIME_CHANGED ||
            intent.action == Intent.ACTION_TIMEZONE_CHANGED
        android.util.Log.i("NazemAlarms", "receiver " + intent.action)
        try {
            AlarmScheduler.run(context.applicationContext, post)
        } catch (_: Exception) {
        }
    }
}
