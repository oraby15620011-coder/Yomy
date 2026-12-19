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

    /**
     * Alarms of the old plan that are already due but missing from the new one. The web app drops an alarm when it
     * closes the thing itself (a focus session that ended while the app was in the background); if Android had not
     * fired the alarm yet (inexact), dropping it would lose the notification. These are kept for one more step.
     */
    fun carryDue(old: List<PlanItem>, new: List<PlanItem>, now: Long, zone: ZoneId): List<PlanItem> {
        val ids = new.map { it.id }.toHashSet()
        return old.filter { it.id !in ids && triggerAt(it, zone) <= now + 1000 && triggerAt(it, zone) > now - GRACE_MS }
    }

    data class Step(val post: List<PlanItem>, val postKeys: List<String>, val keep: List<PlanItem>, val next: Long?)

    /** Identifies one firing of one alarm, so the same alarm is never shown twice even if the plan is sent again. */
    fun key(item: PlanItem, t: Long) = "${item.id}@$t"

    /**
     * What to do at [now]: which alarms to show, which stay planned, and when to wake up next. [fired] holds the
     * alarms already shown (or kept quiet because the app was on screen). The web app keeps sending an alarm for a few
     * minutes after its time, so a late (inexact) alarm still finds it; [fired] stops it from being shown twice.
     * Alarms more than [GRACE_MS] late are dropped, so a reboot after hours off never floods the shade.
     */
    fun step(items: List<PlanItem>, now: Long, zone: ZoneId, fired: Set<String> = emptySet()): Step {
        val due = ArrayList<Pair<PlanItem, Long>>()
        val keep = ArrayList<PlanItem>()
        var next: Long? = null
        val seen = HashSet<Int>()
        for (item in items) {
            if (!seen.add(item.id)) continue
            val t = triggerAt(item, zone)
            if (t <= now + 1000) {
                if (t > now - GRACE_MS && key(item, t) !in fired) due.add(item to t)
            } else {
                keep.add(item)
                if (next == null || t < next) next = t
            }
        }
        val fresh = due.filter { it.second > now - BATCH_MS }
        val post = (if (fresh.isNotEmpty()) fresh else listOfNotNull(due.maxByOrNull { it.second })).sortedBy { it.second }
        return Step(post.map { it.first }, post.map { key(it.first, it.second) }, keep, next)
    }
}
