package com.nazemyomak.app.alarms

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** The alarm plan, kept in the app's private no-backup folder so it survives app restarts and reboots. */
object AlarmStore {
    private const val FILE = "nazem-alarm-plan.json"

    private fun file(ctx: Context) = File(ctx.noBackupFilesDir, FILE)

    fun load(ctx: Context): List<PlanItem> = try {
        val f = file(ctx)
        if (f.exists()) parse(JSONArray(f.readText())) else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    fun save(ctx: Context, items: List<PlanItem>) {
        val arr = JSONArray()
        for (i in items) {
            val o = JSONObject().put("id", i.id).put("at", i.at).put("min", i.min).put("title", i.title).put("body", i.body)
            if (i.day != null) o.put("day", i.day)
            arr.put(o)
        }
        val f = file(ctx)
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeText(arr.toString())
        if (!tmp.renameTo(f)) { f.writeText(arr.toString()); tmp.delete() }
    }

    private const val FIRED = "nazem-alarm-fired.json"

    /** Alarms already shown in the last hours: key -> time it was handled. */
    fun loadFired(ctx: Context): MutableMap<String, Long> = try {
        val f = File(ctx.noBackupFilesDir, FIRED)
        val out = HashMap<String, Long>()
        if (f.exists()) { val o = JSONObject(f.readText()); for (k in o.keys()) out[k] = o.optLong(k) }
        out
    } catch (e: Exception) {
        HashMap()
    }

    fun saveFired(ctx: Context, fired: Map<String, Long>) {
        val o = JSONObject()
        for ((k, v) in fired) o.put(k, v)
        File(ctx.noBackupFilesDir, FIRED).writeText(o.toString())
    }

    fun parse(arr: JSONArray): List<PlanItem> {
        val out = ArrayList<PlanItem>(arr.length())
        for (k in 0 until arr.length()) {
            val o = arr.optJSONObject(k) ?: continue
            if (!o.has("id")) continue
            val day = o.optString("day", "").takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
            val at = o.optLong("at", 0L)
            if (day == null && at <= 0L) continue
            out.add(PlanItem(o.optInt("id"), at, day, o.optInt("min", 0), o.optString("title", "نظم يومك"), o.optString("body", "")))
        }
        return out
    }
}
