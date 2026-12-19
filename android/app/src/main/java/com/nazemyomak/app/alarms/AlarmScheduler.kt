package com.nazemyomak.app.alarms

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.nazemyomak.app.MainActivity
import com.nazemyomak.app.R
import java.time.ZoneId

/**
 * The app's own alarm clock. The web app hands over the whole plan (about a week); only the next alarm is armed in
 * AlarmManager at any time, and each firing shows what is due and arms the one after it. This replaces scheduling
 * through @capacitor/local-notifications, which opened the «Alarms & reminders» screen on its own, re-showed every
 * missed alarm after a reboot, and planned only 36 hours ahead.
 */
object AlarmScheduler {
    const val ACTION_FIRE = "com.nazemyomak.app.ALARM_FIRE"
    const val CHANNEL = "nazem-alarms"
    private const val TAG = "NazemAlarms"
    private const val INEXACT_WINDOW_MS = 10 * 60_000L
    private val lock = Any()

    /** True while the app is on screen: it rings by itself then, so the system notification would be a second sound. */
    @Volatile var appVisible = false

    fun canExact(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    data class Status(val count: Int, val next: Long?, val exact: Boolean)

    fun setPlan(ctx: Context, items: List<PlanItem>): Status = synchronized(lock) {
        val carry = PlanMath.carryDue(AlarmStore.load(ctx), items, System.currentTimeMillis(), ZoneId.systemDefault())
        AlarmStore.save(ctx, items + carry)
        // post = true: an alarm that is already due (a late inexact one the web app still sends) is shown now,
        // unless it was shown before or the app is on screen.
        run(ctx, post = true)
    }

    fun status(ctx: Context): Status = synchronized(lock) {
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val items = AlarmStore.load(ctx)
        val next = items.map { PlanMath.triggerAt(it, zone) }.filter { it > now }.minOrNull()
        Status(items.size, next, canExact(ctx))
    }

    /** Shows what is due (when [post]), drops what was missed, saves the rest and arms the next alarm. */
    fun run(ctx: Context, post: Boolean = true): Status = synchronized(lock) {
        val app = ctx.applicationContext
        val items = AlarmStore.load(app)
        val now = System.currentTimeMillis()
        val fired = AlarmStore.loadFired(app)
        val step = PlanMath.step(items, now, ZoneId.systemDefault(), fired.keys)
        val shown = if (post) step.post.count { show(app, it) } else 0
        val quiet = if (post) step.post.size - shown else 0
        if (post && step.postKeys.isNotEmpty()) {
            for (k in step.postKeys) fired[k] = now
            fired.entries.removeAll { now - it.value > 6 * 3600_000L || it.value > now + 3600_000L }
            AlarmStore.saveFired(app, fired)
        }
        if (step.keep.size != items.size) AlarmStore.save(app, step.keep)
        arm(app, step.next)
        Log.i(TAG, "run post=$post shown=$shown quiet=$quiet dropped=${items.size - step.keep.size - (if (post) step.post.size else 0)} planned=${step.keep.size} next=${step.next} exact=${canExact(app)}")
        Status(step.keep.size, step.next, canExact(app))
    }

    private fun pending(ctx: Context, code: Int): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE)
        return PendingIntent.getBroadcast(ctx, 7700 + code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun arm(ctx: Context, next: Long?) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val exactPi = pending(ctx, 0)
        val windowPi = pending(ctx, 1)
        am.cancel(exactPi)
        am.cancel(windowPi)
        if (next == null) return
        try {
            if (canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, exactPi)
            } else {
                // Without «Alarms & reminders» Android may hold an alarm back. Two inexact alarms: one that may fire
                // during Doze, one with a 10-minute window. Whichever comes first shows the alarm; the other finds
                // nothing due and just arms the next one.
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, exactPi)
                am.setWindow(AlarmManager.RTC_WAKEUP, next, INEXACT_WINDOW_MS, windowPi)
            }
        } catch (e: SecurityException) {
            // permission withdrawn between the check and the call
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, exactPi)
        }
    }

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "منبه الفترات", NotificationManager.IMPORTANCE_HIGH)
        ch.description = "نهاية كل فترة، وجلسات التركيز والابتعاد"
        ch.enableVibration(true)
        ch.enableLights(true)
        ch.lightColor = Color.parseColor("#A855F7")
        nm.createNotificationChannel(ch)
    }

    /** Returns true when a notification was posted (not while the app is on screen, not without permission). */
    private fun show(ctx: Context, item: PlanItem): Boolean {
        if (appVisible) return false
        val nmc = NotificationManagerCompat.from(ctx)
        if (!nmc.areNotificationsEnabled()) return false
        ensureChannel(ctx)
        val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val contentPi = PendingIntent.getActivity(ctx, 7800, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_nazem)
            .setColor(Color.parseColor("#7C3AED"))
            .setContentTitle(item.title)
            .setContentText(item.body.lineSequence().firstOrNull() ?: "")
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()
        return try {
            nmc.notify(item.id, n)
            true
        } catch (e: SecurityException) {
            Log.w(TAG, "notification permission missing")
            false
        }
    }
}
