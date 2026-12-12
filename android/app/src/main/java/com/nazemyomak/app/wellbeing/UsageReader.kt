package com.nazemyomak.app.wellbeing

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import java.util.Calendar

/**
 * Reads foreground time and app opens from UsageStatsManager. Pure Android logic, no Capacitor types,
 * so the plugin class only translates between JavaScript and this.
 * Everything stays on the device: nothing here talks to the network.
 */
class UsageReader(private val context: Context) {

    data class AppUsage(val pkg: String, val label: String, var ms: Long = 0, var opens: Int = 0)
    data class DayUsage(val start: Long, val end: Long, val apps: List<AppUsage>) {
        val totalMs: Long get() = apps.sumOf { it.ms }
    }

    private val pm: PackageManager = context.packageManager
    private val usm: UsageStatsManager? = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val labels = HashMap<String, String>()

    /** Usage Access is a special app access the user turns on in Settings; it is never granted by a dialog. */
    fun hasAccess(): Boolean {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return if (mode == AppOpsManager.MODE_DEFAULT) {
            context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        } else mode == AppOpsManager.MODE_ALLOWED
    }

    fun isSupported(): Boolean = usm != null

    fun label(pkg: String): String = labels.getOrPut(pkg) {
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (e: Exception) {
            pkg
        }
    }

    /** Home screens, the system UI and this app are not counted as screen time spent in apps. */
    private val ignored: Set<String> by lazy {
        val s = HashSet<String>()
        s.add(context.packageName)
        s.add("com.android.systemui")
        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            for (ri in pm.queryIntentActivities(home, 0)) s.add(ri.activityInfo.packageName)
        } catch (_: Exception) {
        }
        s
    }

    fun launchableApps(): List<AppUsage> {
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(main, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it !in ignored }
            .map { AppUsage(it, label(it)) }
            .sortedBy { it.label.lowercase() }
    }

    /** One entry per local calendar day, oldest first, today last. */
    fun daily(days: Int): List<DayUsage> {
        val out = ArrayList<DayUsage>()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -(days - 1))
        for (i in 0 until days) {
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val end = cal.timeInMillis
            out.add(DayUsage(start, end, range(start, end).values.filter { it.ms > 0 || it.opens > 0 }.sortedByDescending { it.ms }))
        }
        return out
    }

    /**
     * Walks the event stream: an app is in the foreground from ACTIVITY_RESUMED until it is paused or stopped,
     * the screen goes off, or another app resumes. An "open" is a resume of an app that was not already in front.
     */
    fun range(start: Long, end: Long): Map<String, AppUsage> {
        val res = HashMap<String, AppUsage>()
        val m = usm ?: return res
        val now = System.currentTimeMillis()
        val stop = minOf(end, now)
        if (stop <= start) return res
        val events = m.queryEvents(start, stop) ?: return res
        val e = UsageEvents.Event()
        var fg: String? = null
        var since = 0L
        fun close(t: Long) {
            val p = fg ?: return
            if (p !in ignored) res.getOrPut(p) { AppUsage(p, label(p)) }.ms += (t - since).coerceAtLeast(0)
            fg = null
        }
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val p = e.packageName ?: continue
            val t = e.timeStamp
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (fg != p) {
                        close(t)
                        if (p !in ignored) res.getOrPut(p) { AppUsage(p, label(p)) }.opens += 1
                        fg = p; since = t
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED, UsageEvents.Event.ACTIVITY_STOPPED -> if (fg == p) close(t)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.KEYGUARD_SHOWN -> close(t)
            }
        }
        close(stop)
        return res
    }
}
