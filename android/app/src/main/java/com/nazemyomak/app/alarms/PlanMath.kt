package com.nazemyomak.app.alarms

import java.time.LocalDate
import java.time.ZoneId

/**
 * One alarm the web app planned. [day] + [min] is a wall-clock time ("2026-12-20", 23 h * 60): it is turned into an
 * instant only when the alarm is armed, so a time-zone change moves it with the phone's clock. Items without [day]
 * (the end of a running focus or shield session) keep their absolute instant [at].
 */
data class PlanItem(
    val id: Int,
    val at: Long,
    val day: String?,
    val min: Int,
    val title: String,
    val body: String
)

/** Pure scheduling rules, kept free of Android classes so JUnit can check them. */
object PlanMath {
    /** An alarm found up to this late (phone was off, clock moved, Doze held it) is still shown. Older ones are dropped. */
    const val GRACE_MS = 5 * 60_000L
    /** Alarms that came due within this window are all shown; of older late ones only the newest. */
    const val BATCH_MS = 60_000L

    fun triggerAt(item: PlanItem, zone: ZoneId): Long {
        val d = item.day ?: return item.at
        return try {
            LocalDate.parse(d).atStartOfDay().plusMinutes(item.min.toLong()).atZone(zone).toInstant().toEpochMilli()
        } catch (e: Exception) {
            item.at
        }
    }

    data class Step(val post: List<PlanItem>, val keep: List<PlanItem>, val next: Long?)

    /**
     * What to do at [now]: which alarms to show, which stay planned, and when to wake up next.
     * Shown and missed alarms leave the plan, so nothing is shown twice and a reboot after hours off
     * never floods the shade with old alarms.
     */
    fun step(items: List<PlanItem>, now: Long, zone: ZoneId): Step {
        val due = ArrayList<Pair<PlanItem, Long>>()
        val keep = ArrayList<PlanItem>()
        var next: Long? = null
        val seen = HashSet<Int>()
        for (item in items) {
            if (!seen.add(item.id)) continue
            val t = triggerAt(item, zone)
            if (t <= now + 1000) {
                if (t > now - GRACE_MS) due.add(item to t)
            } else {
                keep.add(item)
                if (next == null || t < next) next = t
            }
        }
        val fresh = due.filter { it.second > now - BATCH_MS }
        val post = if (fresh.isNotEmpty()) fresh else listOfNotNull(due.maxByOrNull { it.second })
        return Step(post.sortedBy { it.second }.map { it.first }, keep, next)
    }
}
