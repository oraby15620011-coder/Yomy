package com.nazemyomak.app.wellbeing

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import com.getcapacitor.JSArray
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import java.util.concurrent.Executors

/**
 * Bridge between the web UI and Android-only features: usage access, usage reports, opening the
 * phone's own Digital Wellbeing and battery screens. It never blocks or closes other apps.
 */
@CapacitorPlugin(name = "NazemWellbeing")
class NazemWellbeingPlugin : Plugin() {

    private val io = Executors.newSingleThreadExecutor()
    private val reader by lazy { UsageReader(context) }

    private fun needAccess(call: PluginCall): Boolean {
        if (!reader.isSupported()) { call.reject("Usage stats are not supported on this device", "UNSUPPORTED"); return false }
        if (!reader.hasAccess()) { call.reject("Usage access is off", "NO_ACCESS"); return false }
        return true
    }

    @PluginMethod
    fun checkUsageAccess(call: PluginCall) {
        call.resolve(JSObject().put("supported", reader.isSupported()).put("granted", reader.isSupported() && reader.hasAccess()))
    }

    @PluginMethod
    fun openUsageAccessSettings(call: PluginCall) {
        val tries = listOf(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:" + context.packageName)),
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        call.resolve(JSObject().put("opened", start(tries)))
    }

    @PluginMethod
    fun getDailyUsage(call: PluginCall) {
        if (!needAccess(call)) return
        val days = (call.getInt("days", 7) ?: 7).coerceIn(1, 14)
        val limit = (call.getInt("limit", 25) ?: 25).coerceIn(1, 100)
        io.execute {
            try {
                val arr = JSArray()
                for (d in reader.daily(days)) {
                    val apps = JSArray()
                    for (a in d.apps.take(limit)) apps.put(JSObject().put("pkg", a.pkg).put("label", a.label).put("ms", a.ms).put("opens", a.opens))
                    arr.put(JSObject().put("start", d.start).put("end", d.end).put("totalMs", d.totalMs).put("apps", apps))
                }
                call.resolve(JSObject().put("days", arr))
            } catch (e: SecurityException) {
                call.reject("Usage access was turned off", "NO_ACCESS", e)
            } catch (e: Exception) {
                call.reject("Could not read usage: " + e.message, "READ_FAILED", e)
            }
        }
    }

    /** App opens and foreground time between two timestamps, for Focus Shield interruptions. */
    @PluginMethod
    fun getLaunches(call: PluginCall) {
        if (!needAccess(call)) return
        val from = call.getLong("from")
        val to = call.getLong("to") ?: System.currentTimeMillis()
        if (from == null || from >= to) { call.reject("from must be before to", "BAD_RANGE"); return }
        io.execute {
            try {
                val apps = JSArray()
                for (a in reader.range(from, to).values.sortedByDescending { it.opens }) {
                    apps.put(JSObject().put("pkg", a.pkg).put("label", a.label).put("ms", a.ms).put("opens", a.opens))
                }
                call.resolve(JSObject().put("apps", apps))
            } catch (e: SecurityException) {
                call.reject("Usage access was turned off", "NO_ACCESS", e)
            } catch (e: Exception) {
                call.reject("Could not read usage: " + e.message, "READ_FAILED", e)
            }
        }
    }

    @PluginMethod
    fun listApps(call: PluginCall) {
        io.execute {
            try {
                val apps = JSArray()
                for (a in reader.launchableApps()) apps.put(JSObject().put("pkg", a.pkg).put("label", a.label))
                call.resolve(JSObject().put("apps", apps))
            } catch (e: Exception) {
                call.reject("Could not list apps: " + e.message, "LIST_FAILED", e)
            }
        }
    }

    /** The phone's own Digital Wellbeing is what can really pause an app; we only open it. */
    @PluginMethod
    fun openDigitalWellbeing(call: PluginCall) {
        val pm = context.packageManager
        val tries = ArrayList<Intent>()
        tries.add(Intent().setComponent(ComponentName("com.google.android.apps.wellbeing", "com.google.android.apps.wellbeing.settings.TopLevelSettingsActivity")))
        pm.getLaunchIntentForPackage("com.google.android.apps.wellbeing")?.let { tries.add(it) }
        pm.getLaunchIntentForPackage("com.samsung.android.forest")?.let { tries.add(it) }
        tries.add(Intent(Settings.ACTION_SETTINGS))
        call.resolve(JSObject().put("opened", start(tries)))
    }

    /** Opens the battery optimization list. We do not ask for REQUEST_IGNORE_BATTERY_OPTIMIZATIONS. */
    @PluginMethod
    fun openBatterySettings(call: PluginCall) {
        call.resolve(JSObject().put("opened", start(listOf(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), Intent(Settings.ACTION_SETTINGS)))))
    }

    @PluginMethod
    fun checkBattery(call: PluginCall) {
        val pmgr = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        call.resolve(JSObject().put("ignoringOptimizations", pmgr?.isIgnoringBatteryOptimizations(context.packageName) == true))
    }

    private fun start(tries: List<Intent>): String {
        for (i in tries) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activity?.startActivity(i) ?: context.startActivity(i)
                return i.action ?: i.component?.packageName ?: i.`package` ?: "intent"
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return ""
    }

    override fun handleOnDestroy() {
        io.shutdown()
        super.handleOnDestroy()
    }
}
