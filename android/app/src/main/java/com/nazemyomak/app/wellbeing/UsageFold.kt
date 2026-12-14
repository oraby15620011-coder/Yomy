package com.nazemyomak.app.wellbeing

/**
 * Turns Android's usage event stream into foreground time and opens per app. Pure Kotlin, so it is unit tested.
 *
 * An app is in front from ACTIVITY_RESUMED until the activity that resumed is paused or stopped, the screen goes off,
 * or another app resumes. Inside one app, Android reports A paused → B resumed → A stopped when the user moves from
 * screen A to screen B, so a pause or stop only ends the time when it belongs to the activity that is in front, and a
 * resume of the same app right after its own pause continues the same visit instead of counting a new open.
 */
object UsageFold {
    // Values of android.app.usage.UsageEvents.Event, copied so this file needs no Android classes.
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val ACTIVITY_STOPPED = 23
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_SHOWN = 17

    /** A resume of the same app within this time after it left the front is the same visit (moving between its screens). */
    const val SAME_VISIT_MS = 2000L

    class Ev(val type: Int, val pkg: String, val cls: String?, val t: Long)
    class Acc(var ms: Long = 0, var opens: Int = 0)

    fun fold(events: Iterator<Ev>, stop: Long, ignored: (String) -> Boolean): Map<String, Acc> {
        val res = LinkedHashMap<String, Acc>()
        var fg: String? = null
        var fgCls: String? = null
        var since = 0L
        var lastPkg: String? = null
        var lastEnd = 0L
        fun close(t: Long) {
            val p = fg ?: return
            if (!ignored(p)) res.getOrPut(p) { Acc() }.ms += (t - since).coerceAtLeast(0)
            lastPkg = p; lastEnd = t
            fg = null; fgCls = null
        }
        for (e in events) {
            when (e.type) {
                ACTIVITY_RESUMED -> {
                    if (fg == e.pkg) { fgCls = e.cls; continue }
                    close(e.t)
                    val sameVisit = lastPkg == e.pkg && e.t - lastEnd <= SAME_VISIT_MS
                    if (!sameVisit && !ignored(e.pkg)) res.getOrPut(e.pkg) { Acc() }.opens += 1
                    fg = e.pkg; fgCls = e.cls; since = e.t
                }
                ACTIVITY_PAUSED, ACTIVITY_STOPPED ->
                    if (fg == e.pkg && (fgCls == null || e.cls == null || e.cls == fgCls)) close(e.t)
                SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN -> { close(e.t); lastPkg = null }
            }
        }
        close(stop)
        return res
    }
}
