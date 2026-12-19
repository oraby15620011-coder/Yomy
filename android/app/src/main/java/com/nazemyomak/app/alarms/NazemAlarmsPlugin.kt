package com.nazemyomak.app.alarms

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin

/**
 * Alarms while the app is closed, and the notification permission state. Nothing here opens a settings screen or a
 * permission dialog unless the web app calls it from a button the user pressed.
 */
@CapacitorPlugin(name = "NazemAlarms")
class NazemAlarmsPlugin : Plugin() {

    private val prefs by lazy { context.getSharedPreferences("nazem-perm", Context.MODE_PRIVATE) }

    override fun load() {
        AlarmScheduler.ensureChannel(context)
    }

    private fun statusJson(s: AlarmScheduler.Status) =
        JSObject().put("count", s.count).put("next", s.next ?: 0L).put("exact", s.exact)

    @PluginMethod
    fun setPlan(call: PluginCall) {
        val arr = call.getArray("items")
        if (arr == null) { call.reject("items missing", "BAD_PLAN"); return }
        try {
            call.resolve(statusJson(AlarmScheduler.setPlan(context, AlarmStore.parse(arr))))
        } catch (e: Exception) {
            call.reject("Could not save the alarm plan: " + e.message, "SAVE_FAILED", e)
        }
    }

    @PluginMethod
    fun status(call: PluginCall) {
        call.resolve(statusJson(AlarmScheduler.status(context)))
    }

    /**
     * Notification permission as the app should treat it. blocked = asking again would show nothing (Android stops
     * showing the dialog after the user declined it twice, and below Android 13 there is no dialog), so the only way
     * is the app's notification settings, opened from a button.
     */
    @PluginMethod
    fun notifState(call: PluginCall) {
        val enabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val asked = prefs.getBoolean("asked", false)
        val blocked = !enabled && if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val act = activity
            asked && (act == null || !ActivityCompat.shouldShowRequestPermissionRationale(act, Manifest.permission.POST_NOTIFICATIONS))
        } else true
        call.resolve(JSObject().put("enabled", enabled).put("asked", asked).put("blocked", blocked))
    }

    @PluginMethod
    fun noteAsked(call: PluginCall) {
        prefs.edit().putBoolean("asked", true).putLong("askedAt", System.currentTimeMillis()).apply()
        call.resolve()
    }

    @PluginMethod
    fun openNotificationSettings(call: PluginCall) {
        val tries = listOf(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
        )
        for (i in tries) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                (activity ?: context).startActivity(i)
                call.resolve(JSObject().put("opened", true)); return
            } catch (_: Exception) {
            }
        }
        call.resolve(JSObject().put("opened", false))
    }

    override fun handleOnResume() {
        super.handleOnResume()
        AlarmScheduler.appVisible = true
    }

    override fun handleOnPause() {
        AlarmScheduler.appVisible = false
        super.handleOnPause()
    }
}
